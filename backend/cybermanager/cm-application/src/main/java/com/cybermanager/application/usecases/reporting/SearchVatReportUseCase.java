package com.cybermanager.application.usecases.reporting;

import com.cybermanager.application.ports.monitoring.DailyMonitoringQuery;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.application.views.reporting.VatReportRow;
import com.cybermanager.application.views.reporting.VatReportView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Transactional(readOnly = true)
public class SearchVatReportUseCase {

    private static final LocalDate EARLIEST_DATE = LocalDate.of(1, 1, 1);
    private static final LocalDate LATEST_DATE = LocalDate.of(9999, 12, 31);

    private final DailyMonitoringQuery monitoringQuery;
    private final CustomerRepository customers;

    public SearchVatReportUseCase(DailyMonitoringQuery monitoringQuery, CustomerRepository customers) {
        this.monitoringQuery = monitoringQuery;
        this.customers = customers;
    }

    public VatReportView execute(VatReportQuery query) {
        LocalDate start = query.startDate() == null ? EARLIEST_DATE : query.startDate();
        LocalDate end = query.endDate() == null ? LATEST_DATE : query.endDate();
        if (start.isBefore(EARLIEST_DATE) || end.isAfter(LATEST_DATE) || end.isBefore(start)) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.VAT_REPORT_PERIOD_INVALID,
                    "Choisissez une période valide pour le rapport de TVA.");
        }

        var activity = monitoringQuery.getVatReportActivity(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        var matchingPurchases = matchingPurchases(query, activity);
        var customerIds = matchingPurchases.stream().map(VatActivityView::customerId).filter(Objects::nonNull)
                .distinct().map(CustomerId::new).toList();
        var names = customers.findByIds(customerIds).stream()
                .collect(Collectors.toMap(customer -> customer.id().value(), Customer::name));
        String customerFilter = normalized(query.customer());
        var rows = matchingPurchases.stream()
                .map(item -> new VatReportRow(item, names.get(item.customerId())))
                .filter(row -> normalized(row.customerName()).contains(customerFilter))
                .toList();

        var categories = Stream.concat(activity.stream().map(VatActivityView::category), Stream.of(query.category()))
                .filter(Objects::nonNull).filter(category -> !category.isBlank())
                .distinct().sorted(Comparator.comparing(SearchVatReportUseCase::normalized)).toList();
        var purchaseTotal = rows.stream().map(row -> row.purchase().purchaseAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        var vatTotal = rows.stream().map(row -> row.purchase().vatAmount())
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        long missingVatCount = rows.stream().filter(row -> row.purchase().vatAmount() == null).count();
        return new VatReportView(rows, categories, purchaseTotal, vatTotal, missingVatCount);
    }

    private List<VatActivityView> matchingPurchases(VatReportQuery query, List<VatActivityView> activity) {
        String term = normalized(query.item());
        return activity.stream()
                .filter(item -> query.type() == null || query.type().name().equals(item.purchaseType()))
                .filter(item -> query.category().isBlank() || query.category().equals(item.category()))
                .filter(item -> normalized(item.label()).contains(term))
                .toList();
    }

    private static String normalized(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

}
