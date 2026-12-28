package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerArchiveCandidateView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.queries.customer.SearchCustomerArchiveCandidatesQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class SearchCustomerArchiveCandidatesUseCase {

    private final CustomerRepository customerRepository;
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;
    private final CafeSessionRepository sessionRepository;

    public SearchCustomerArchiveCandidatesUseCase(
            CustomerRepository customerRepository,
            SaleRepository saleRepository,
            DebtRepository debtRepository,
            CafeSessionRepository sessionRepository
    ) {
        this.customerRepository = customerRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomerArchiveCandidateView> execute(SearchCustomerArchiveCandidatesQuery query) {
        return archiveCandidates(query.startDate(), query.endDate(), query.type()).stream()
                .map(candidate -> new CustomerArchiveCandidateView(
                        candidate.customer().id().value(),
                        candidate.customer().name(),
                        candidate.customer().type().name(),
                        candidate.customer().status().name(),
                        candidate.customer().remainingMinutes(),
                        candidate.latestActivityAt(),
                        candidate.sessions().size(),
                        candidate.sales().size(),
                        candidate.debts().size(),
                        candidate.salesTotal(),
                        candidate.debtTotal()
                ))
                .toList();
    }

    private List<ArchiveCustomerCandidate> archiveCandidates(LocalDate startDate, LocalDate endDate, String type) {
        validateArchivePeriod(startDate, endDate);
        CustomerType customerType = requestedArchiveCustomerType(type);
        List<Customer> customers = customerRepository.search("", customerType);
        List<ArchiveCustomerCandidate> result;

        if (customers.isEmpty()) {
            result = List.of();
        } else {
            var customerIds = customers.stream().map(Customer::id).toList();
            Map<CustomerId, List<Sale>> salesByCustomer = saleRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(Sale::customerId));
            Map<CustomerId, List<DebtRecord>> debtsByCustomer = debtRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(DebtRecord::customerId));
            Map<CustomerId, List<com.cybermanager.domain.businessobjects.session.CafeSession>> sessionsByCustomer = sessionRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(com.cybermanager.domain.businessobjects.session.CafeSession::customerId));

            LocalDateTime start = startDate.atStartOfDay();
            LocalDateTime endExclusive = endDate.plusDays(1).atStartOfDay();

            result = customers.stream()
                    .map(customer -> buildArchiveCandidate(customer, salesByCustomer.getOrDefault(customer.id(), List.of()), debtsByCustomer.getOrDefault(customer.id(), List.of()), sessionsByCustomer.getOrDefault(customer.id(), List.of()), start, endExclusive))
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(ArchiveCustomerCandidate::latestActivityAt).thenComparing(candidate -> candidate.customer().name()))
                    .toList();
        }

        return result;
    }

    private ArchiveCustomerCandidate buildArchiveCandidate(
            Customer customer,
            List<Sale> sales,
            List<DebtRecord> debts,
            List<com.cybermanager.domain.businessobjects.session.CafeSession> sessions,
            LocalDateTime start,
            LocalDateTime endExclusive
    ) {
        boolean hasUnclosedSession = sessions.stream().anyMatch(session -> session.endedAt() == null || !session.paid());
        boolean hasOpenDebt = debts.stream().anyMatch(debt -> debt.status() == DebtStatus.OPEN);
        ArchiveCustomerCandidate result = null;

        if (!hasUnclosedSession && customer.type() == CustomerType.WALK_IN && !hasOpenDebt && customer.remainingMinutes() <= 0) {
            LocalDateTime latestActivityAt = latestActivityAt(sales, debts, sessions);

            if (latestActivityAt != null && !latestActivityAt.isBefore(start) && latestActivityAt.isBefore(endExclusive)) {
                BigDecimal salesTotal = sales.stream()
                        .map(sale -> sale.totalAmount().amount())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal debtTotal = debts.stream()
                        .map(debt -> debt.amount().amount())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                result = new ArchiveCustomerCandidate(customer, latestActivityAt, sessions, sales, debts, salesTotal, debtTotal);
            }
        }

        return result;
    }

    private LocalDateTime latestActivityAt(
            List<Sale> sales,
            List<DebtRecord> debts,
            List<com.cybermanager.domain.businessobjects.session.CafeSession> sessions
    ) {
        return java.util.stream.Stream.of(
                        sales.stream().map(Sale::soldAt),
                        debts.stream().map(DebtRecord::createdAt),
                        sessions.stream().map(session -> session.endedAt() != null ? session.endedAt() : session.startedAt())
                )
                .flatMap(Function.identity())
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);
    }

    private void validateArchivePeriod(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.ARCHIVE_PERIOD_REQUIRED, "Archive period is required");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.ARCHIVE_PERIOD_INVALID, "Archive end date must be after start date");
        }
    }

    private CustomerType requestedArchiveCustomerType(String type) {
        CustomerType result;

        if (type == null || type.isBlank()) {
            result = CustomerType.WALK_IN;
        } else {
            CustomerType requestedType = CustomerType.valueOf(type.toUpperCase());
            result = requestedType == CustomerType.SUBSCRIBER
                    ? CustomerType.SUBSCRIBER
                    : CustomerType.WALK_IN;
        }

        return result;
    }

}
