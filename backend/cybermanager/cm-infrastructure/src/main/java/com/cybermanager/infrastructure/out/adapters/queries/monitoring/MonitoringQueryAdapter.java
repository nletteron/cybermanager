package com.cybermanager.infrastructure.out.adapters.queries.monitoring;

import com.cybermanager.application.ports.monitoring.DailyMonitoringQuery;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.views.monitoring.CollectedSaleView;
import com.cybermanager.application.views.monitoring.DailyCustomerActivityView;
import com.cybermanager.application.views.monitoring.DailyCustomerView;
import com.cybermanager.application.views.monitoring.GiftActivityView;
import com.cybermanager.application.views.monitoring.SaleActivityView;
import com.cybermanager.application.views.monitoring.SessionActivityView;
import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer.CustomerJpaRepository;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer.DebtJpaRepository;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.sales.SaleJpaRepository;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.session.CafeSessionJpaRepository;
import com.cybermanager.infrastructure.out.entities.customer.CustomerJpaEntity;
import com.cybermanager.infrastructure.out.entities.customer.DebtJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleLineJpaEntity;
import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class MonitoringQueryAdapter implements DailyMonitoringQuery {

    private final CustomerJpaRepository customerRepository;
    private final SaleJpaRepository saleRepository;
    private final CafeSessionJpaRepository sessionRepository;
    private final DebtJpaRepository debtRepository;
    private final MonitoringVatQuery vatQuery;

    public MonitoringQueryAdapter(
            CustomerJpaRepository customerRepository,
            SaleJpaRepository saleRepository,
            CafeSessionJpaRepository sessionRepository,
            DebtJpaRepository debtRepository,
            MonitoringVatQuery vatQuery
    ) {
        this.customerRepository = customerRepository;
        this.saleRepository = saleRepository;
        this.sessionRepository = sessionRepository;
        this.debtRepository = debtRepository;
        this.vatQuery = vatQuery;
    }

    @Override
    public List<DailyCustomerView> getDailyCustomers(LocalDateTime start, LocalDateTime endExclusive, boolean includeCollections) {
        var sales = saleRepository.findBySoldAtGreaterThanEqualAndSoldAtLessThan(start, endExclusive);
        var sessions = sessionRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(start, endExclusive);
        var openDebts = debtRepository.findByStatus("OPEN");
        var salesByCustomer = sales.stream().collect(Collectors.groupingBy(sale -> sale.customerId));
        var sessionsByCustomer = sessions.stream().collect(Collectors.groupingBy(session -> session.customerId));
        var debtsByCustomer = openDebts.stream().collect(Collectors.groupingBy(debt -> debt.customerId));
        var periodDebtsByCustomer = debtsInPeriod(openDebts, start, endExclusive).stream()
                .collect(Collectors.groupingBy(debt -> debt.customerId));
        var vatByCustomer = vatQuery.activity(sales, sessionRepository.findChargedSessions(start, endExclusive))
                .collect(Collectors.groupingBy(VatActivityView::customerId));
        var customerIds = new HashSet<>(salesByCustomer.keySet());
        customerIds.addAll(sessionsByCustomer.keySet());
        customerIds.addAll(periodDebtsByCustomer.keySet());
        customerIds.addAll(vatByCustomer.keySet());
        customerIds.addAll(debtRepository.findCustomersWithGifts(start, endExclusive));

        return customerRepository.findAllById(customerIds).stream()
                .map(customer -> toDailyCustomerView(
                        customer,
                        salesByCustomer.getOrDefault(customer.id, List.of()),
                        sessionsByCustomer.getOrDefault(customer.id, List.of()),
                        periodDebtsByCustomer.getOrDefault(customer.id, List.of()),
                        saleDebts(debtsByCustomer.getOrDefault(customer.id, List.of())),
                        vatByCustomer.getOrDefault(customer.id, List.of()),
                        includeCollections
                ))
                .sorted(Comparator.comparing(DailyCustomerView::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private DailyCustomerView toDailyCustomerView(
            CustomerJpaEntity customer,
            List<SaleJpaEntity> sales,
            List<CafeSessionJpaEntity> sessions,
            List<DebtJpaEntity> periodDebts,
            Map<UUID, BigDecimal> saleDebts,
            List<VatActivityView> vatActivity,
            boolean includeCollections
    ) {
        var vatAmounts = vatActivity.stream().map(VatActivityView::vatAmount).filter(Objects::nonNull).toList();
        return new DailyCustomerView(
                customer.id,
                customer.name,
                "SUBSCRIBER".equals(customer.type) ? "Abonne" : "Client",
                customer.remainingMinutes,
                sessions.stream().mapToInt(session -> session.consumedMinutes == null ? 0 : session.consumedMinutes).sum(),
                sales.stream().map(sale -> sale.totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add),
                debtTotal(periodDebts),
                collectedTotal(sales, saleDebts),
                resolveSessionState(sessions),
                vatAmounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add),
                vatActivity.size() - vatAmounts.size(),
                includeCollections ? sales.stream().map(sale -> toCollectedSale(sale, saleDebts)).toList() : List.of()
        );
    }

    @Override
    public List<VatActivityView> getVatActivity(LocalDateTime start, LocalDateTime endExclusive) {
        return vatActivity(start, endExclusive, false);
    }

    @Override
    public List<VatActivityView> getVatReportActivity(LocalDateTime start, LocalDateTime endExclusive) {
        return vatActivity(start, endExclusive, true);
    }

    private List<VatActivityView> vatActivity(LocalDateTime start, LocalDateTime endExclusive, boolean includeCategories) {
        var sales = saleRepository.findBySoldAtGreaterThanEqualAndSoldAtLessThan(start, endExclusive);
        var sessions = sessionRepository.findChargedSessions(start, endExclusive);
        return vatQuery.activity(sales, sessions, includeCategories)
                .sorted(Comparator.comparing(VatActivityView::purchasedAt).reversed()
                        .thenComparing(VatActivityView::label, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(VatActivityView::customerId))
                .toList();
    }

    @Override
    public DailyCustomerActivityView getDailyCustomerActivity(UUID customerId, LocalDateTime start, LocalDateTime endExclusive) {
        var customer = customerRepository.findById(customerId).orElseThrow(() -> new IllegalArgumentException("Customer not found"));
        var sales = saleRepository.findByCustomerIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(customerId, start, endExclusive);
        var sessions = sessionRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(start, endExclusive).stream()
                .filter(session -> session.customerId.equals(customerId))
                .toList();
        var debts = debtRepository.findByCustomerId(customerId);
        var openDebts = debts.stream()
                .filter(debt -> DebtStatus.OPEN.name().equals(debt.status))
                .toList();
        var saleDebts = saleDebts(openDebts);

        return new DailyCustomerActivityView(
                customer.id,
                customer.name,
                sales.stream()
                        .sorted(Comparator.comparing((SaleJpaEntity sale) -> sale.soldAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                        .flatMap(sale -> sale.lines.stream().map(line -> toSaleActivity(sale, line, saleDebts.containsKey(sale.id))))
                        .toList(),
                sessions.stream()
                        .sorted(Comparator.comparing((CafeSessionJpaEntity session) -> session.startedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                        .map(this::toSessionActivity)
                        .toList(),
                debts.stream()
                        .filter(debt -> DebtStatus.GIFT.name().equals(debt.status) && debt.settledAt != null
                                && !debt.settledAt.isBefore(start) && debt.settledAt.isBefore(endExclusive))
                        .sorted(Comparator.comparing((DebtJpaEntity debt) -> debt.settledAt).reversed().thenComparing(debt -> debt.id))
                        .map(debt -> new GiftActivityView(debt.id, debt.label, debt.amount, debt.settledAt))
                        .toList(),
                collectedTotal(sales, saleDebts),
                debtTotal(debtsInPeriod(openDebts, start, endExclusive))
        );
    }

    private List<DebtJpaEntity> debtsInPeriod(List<DebtJpaEntity> debts, LocalDateTime start, LocalDateTime endExclusive) {
        return debts.stream()
                .filter(debt -> !debt.createdAt.isBefore(start) && debt.createdAt.isBefore(endExclusive))
                .toList();
    }

    private Map<UUID, BigDecimal> saleDebts(List<DebtJpaEntity> openDebts) {
        return openDebts.stream()
                .filter(debt -> debt.saleId != null)
                .collect(Collectors.toMap(debt -> debt.saleId, debt -> debt.amount, BigDecimal::add));
    }

    private BigDecimal collectedTotal(List<SaleJpaEntity> sales, Map<UUID, BigDecimal> saleDebts) {
        return sales.stream()
                .map(sale -> collectedAmount(sale, saleDebts.getOrDefault(sale.id, BigDecimal.ZERO)))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private CollectedSaleView toCollectedSale(SaleJpaEntity sale, Map<UUID, BigDecimal> saleDebts) {
        var openDebt = saleDebts.getOrDefault(sale.id, BigDecimal.ZERO);
        String label = sale.lines.stream()
                .map(line -> line.quantity + " × " + line.label)
                .collect(Collectors.joining(", "));
        return new CollectedSaleView(sale.id, label, sale.soldAt, sale.totalAmount, openDebt, collectedAmount(sale, openDebt));
    }

    private BigDecimal collectedAmount(SaleJpaEntity sale, BigDecimal openDebt) {
        return sale.totalAmount.subtract(openDebt);
    }

    private BigDecimal debtTotal(List<DebtJpaEntity> debts) {
        return debts.stream().map(debt -> debt.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private SaleActivityView toSaleActivity(SaleJpaEntity sale, SaleLineJpaEntity line, boolean debt) {
        return new SaleActivityView(line.label, line.quantity, line.totalPrice, debt, sale.soldAt);
    }

    private SessionActivityView toSessionActivity(CafeSessionJpaEntity session) {
        return new SessionActivityView(
                "Session du %s au %s".formatted(format(session.startedAt), format(session.endedAt)),
                session.startedAt,
                session.endedAt
        );
    }

    private String resolveSessionState(List<CafeSessionJpaEntity> sessions) {
        return sessions.stream()
                .max(Comparator.comparing(session -> session.startedAt))
                .map(this::resolveSessionState)
                .orElse("Terminee");
    }

    private String resolveSessionState(CafeSessionJpaEntity session) {
        String result;

        if (session.endedAt == null && session.pausedAt != null) {
            result = "Pause";
        } else if (session.endedAt == null) {
            result = "En cours";
        } else {
            result = Boolean.TRUE.equals(session.paid) ? "Paye" : "Terminee";
        }

        return result;
    }

    private String format(LocalDateTime value) {
        return value == null ? "-" : DateTimeLabelFormatter.format(value);
    }

}


