package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.AdjustedSessionTime;
import com.cybermanager.application.services.sales.InvoiceNumberGenerator;
import com.cybermanager.application.services.sales.InvoicePdfRenderer;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.views.sales.InvoicePdfView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Invoice;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.PaySessionAndCreateInvoiceCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.InvoiceLine;
import com.cybermanager.domain.valueobjects.sales.InvoiceStatus;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class PaySessionAndCreateInvoiceUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(PaySessionAndCreateInvoiceUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final CustomerRepository customerRepository;
    private final ConnectionPricingRepository connectionPricingRepository;
    private final DebtRepository debtRepository;
    private final SaleRepository saleRepository;
    private final SubscriptionOfferRepository subscriptionOfferRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoicePdfRenderer invoicePdfRenderer;
    private final InvoiceNumberGenerator invoiceNumberGenerator;

    public PaySessionAndCreateInvoiceUseCase(
            CafeSessionRepository sessionRepository,
            CustomerRepository customerRepository,
            ConnectionPricingRepository connectionPricingRepository,
            DebtRepository debtRepository,
            SaleRepository saleRepository,
            SubscriptionOfferRepository subscriptionOfferRepository,
            InvoiceRepository invoiceRepository,
            InvoicePdfRenderer invoicePdfRenderer,
            InvoiceNumberGenerator invoiceNumberGenerator
    ) {

        this.sessionRepository = sessionRepository;
        this.customerRepository = customerRepository;
        this.connectionPricingRepository = connectionPricingRepository;
        this.debtRepository = debtRepository;
        this.saleRepository = saleRepository;
        this.subscriptionOfferRepository = subscriptionOfferRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoicePdfRenderer = invoicePdfRenderer;
        this.invoiceNumberGenerator = invoiceNumberGenerator;
    }

    public InvoicePdfView execute(PaySessionAndCreateInvoiceCommand command) {
        LOGGER.info("Paying stopped session with invoice sessionId={} amountPaid={} withoutVat={}",
                command.sessionId(), command.amountPaid(), command.withoutVat());
        var result = settleSession(command.sessionId(), command.amountPaid(), command.subscriptionOfferIds(),
                command.createSubscriptionDebt(), command.withoutVat());
        Invoice invoice = createInvoiceForPaidSession(result);
        return new InvoicePdfView(
                invoice.id(),
                invoice.invoiceNumber(),
                invoice.invoiceNumber() + ".pdf",
                "application/pdf",
                invoicePdfRenderer.render(invoice)
        );
    }

    private String sessionDebtLabel(CustomerType customerType, LocalDateTime startedAt) {
        return customerType == CustomerType.SUBSCRIBER
                ? "Depassement abonnement du " + DateTimeLabelFormatter.format(startedAt)
                : "Session du " + DateTimeLabelFormatter.format(startedAt);
    }

    private Customer applyPaymentSubscriptionOffers(CafeSession session, Customer customer, List<java.util.UUID> subscriptionOfferIds,
                                                    boolean createSubscriptionDebt, boolean withoutVat) {
        Customer updatedCustomer = customer;

        if (subscriptionOfferIds != null && !subscriptionOfferIds.isEmpty() && subscriptionOfferRepository == null) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SUBSCRIPTION_OFFERS_UNAVAILABLE, "Subscription offers are unavailable");
        }

        if (subscriptionOfferIds != null && !subscriptionOfferIds.isEmpty()) {
            for (var subscriptionOfferId : subscriptionOfferIds) {
                var offer = subscriptionOfferRepository.findById(new SubscriptionOfferId(subscriptionOfferId))
                        .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SUBSCRIPTION_OFFER_NOT_FOUND, "Subscription offer not found"));
                updatedCustomer = customerRepository.save(updatedCustomer.addSubscriptionMinutes(offer.includedMinutes()));
                var sale = Sale.create(
                        updatedCustomer.id(),
                        session.id().value(),
                        SaleType.SUBSCRIPTION,
                        LocalDateTime.now(),
                        List.of(SaleLine.withVatRate(offer.name(), 1, offer.price(), offer.price(),
                                withoutVat ? BigDecimal.ZERO : offer.vatRate())),
                        offer.price()
                );
                var offerSale = saleRepository.save(withoutVat ? sale.excludeFromVat(session.id().value()) : sale);
                if (createSubscriptionDebt) {
                    debtRepository.save(DebtRecord.createForSale(
                            updatedCustomer.id(),
                            debtLabelForSale(offerSale),
                            offerSale.totalAmount(),
                            LocalDateTime.now(), offerSale.id().value()));
                }
            }
        }

        return updatedCustomer;
    }

    private String debtLabelForSale(Sale sale) {
        return switch (sale.type()) {
            case PRODUCTS -> sale.lines().stream()
                    .map(line -> line.quantity() + " x " + line.label())
                    .reduce((left, right) -> left + ", " + right)
                    .map(label -> label + " du " + DateTimeLabelFormatter.format(sale.soldAt()))
                    .orElse("Vente produits du " + DateTimeLabelFormatter.format(sale.soldAt()));
            case SUBSCRIPTION -> "Vente abonnement du " + DateTimeLabelFormatter.format(sale.soldAt());
            case CONNECTION_TIME -> "Vente temps du " + DateTimeLabelFormatter.format(sale.soldAt());
        };
    }

    private SessionFinancialSnapshot computeFinancialSnapshot(CafeSession session, Customer customer) {
        LocalDateTime referenceTime = session.endedAt() == null ? LocalDateTime.now() : session.endedAt();
        int consumedMinutes = session.endedAt() == null ? session.consumedMinutesUntil(referenceTime) : Math.max(0, (session.consumedSeconds() + 59) / 60);
        var connectionPrice = new ConnectionPrice(session.calculatedPrice(), session.connectionVatAmount());
        if (session.manualCreditMinutes() != null) {
            connectionPrice = AdjustedSessionTime.quote(session, customer, connectionPricingRepository);
        } else if (customer.type() == CustomerType.WALK_IN) {
            if (session.endedAt() == null) {
                connectionPrice = connectionPricingRepository.getCurrentRule().quoteForMinutes(consumedMinutes);
            }
        } else {
            int overtimeMinutes = session.active()
                    ? Math.max(0, consumedMinutes - customer.remainingMinutes())
                    : session.billableMinutes(customer.remainingMinutes());
            var recomputedPrice = overtimeMinutes > 0
                    ? connectionPricingRepository.getCurrentRule().quoteForMinutes(overtimeMinutes)
                    : new ConnectionPrice(Money.of("0"), Money.of("0"));
            if (session.endedAt() == null || recomputedPrice.grossPrice().amount().compareTo(connectionPrice.grossPrice().amount()) < 0) {
                connectionPrice = recomputedPrice;
            }
        }
        Money connectionAmount = connectionPrice.grossPrice();

        var salesOfSession = saleRepository.findByCustomerId(customer.id()).stream()
                .filter(sale -> session.id().value().equals(sale.sessionId())
                        || (sale.sessionId() == null && !sale.soldAt().isBefore(session.startedAt()) && !sale.soldAt().isAfter(referenceTime)))
                .toList();
        Money purchasesAmount = salesOfSession.stream()
                .map(Sale::totalAmount)
                .reduce(Money.of("0"), Money::add);
        var allOpenDebts = debtRepository.findByCustomerId(customer.id()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN)
                .toList();
        Money openDebtAmount = allOpenDebts.stream()
                .map(DebtRecord::amount)
                .reduce(Money.of("0"), Money::add);
        var payableSales = salesOfSession.stream()
                .filter(sale -> allOpenDebts.stream().noneMatch(debt ->
                        debt.isForSale(sale.id())))
                .toList();
        BigDecimal payablePurchasesAmount = payableSales.stream()
                .map(sale -> sale.totalAmount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal dueConnectionAmount = session.paid() ? BigDecimal.ZERO : connectionAmount.amount();
        BigDecimal paidConnectionAmount = session.paid() ? connectionAmount.amount() : BigDecimal.ZERO;
        return new SessionFinancialSnapshot(
                connectionAmount,
                purchasesAmount,
                openDebtAmount,
                payablePurchasesAmount,
                new Money(dueConnectionAmount.add(payablePurchasesAmount)),
                new Money(payablePurchasesAmount.add(paidConnectionAmount)),
                connectionPrice.vatAmount(),
                payableSales
        );
    }

    private PaidSessionResult settleSession(java.util.UUID sessionId, BigDecimal amountPaid, List<java.util.UUID> subscriptionOfferIds,
                                            boolean createSubscriptionDebt, boolean withoutVat) {
        var session = sessionRepository.findByIdForUpdate(new SessionId(sessionId))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
        if (session.endedAt() == null) {
            LOGGER.warn("Pay rejected because session is still active sessionId={}", sessionId);
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_NOT_STOPPED, "Session must be stopped before payment");
        }
        if (session.paid()) {
            LOGGER.warn("Pay rejected because session is already paid sessionId={}", sessionId);
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_PAID, "Session is already paid");
        }
        var customer = customerRepository.findById(session.customerId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));

        customer = applyPaymentSubscriptionOffers(session, customer, subscriptionOfferIds, createSubscriptionDebt, withoutVat);

        SessionFinancialSnapshot snapshot = computeFinancialSnapshot(session, customer);
        customer = deductRetroactiveSubscriptionMinutes(session, customer, subscriptionOfferIds);
        BigDecimal paid = amountPaid == null ? BigDecimal.ZERO : amountPaid.max(BigDecimal.ZERO);
        BigDecimal expected = snapshot.totalAmountDue().amount();
        BigDecimal remainingAmount = expected.subtract(paid).max(BigDecimal.ZERO);

        if (remainingAmount.signum() > 0) {
            debtRepository.save(DebtRecord.create(
                    customer.id(),
                    sessionDebtLabel(customer.type(), session.startedAt()),
                    new Money(remainingAmount),
                    LocalDateTime.now()
            ));
            LOGGER.info("Remaining session amount moved to debt sessionId={} customerId={} remainingAmount={}", session.id().value(), customer.id().value(), remainingAmount);
        }

        if (withoutVat) {
            saleRepository.excludeFromVat(snapshot.payableSales().stream().map(Sale::id).toList(), session.id());
        }
        var paidSession = sessionRepository.save(session.settle(snapshot.connectionAmount(), snapshot.connectionVatAmount(), LocalDateTime.now(), withoutVat));
        LOGGER.info("Session marked as paid sessionId={} customerId={} expectedAmount={} paidAmount={}", paidSession.id().value(), customer.id().value(), expected, paid);
        return new PaidSessionResult(customer, paidSession, snapshot);
    }

    private Customer deductRetroactiveSubscriptionMinutes(CafeSession session, Customer customer, List<java.util.UUID> subscriptionOfferIds) {
        Customer updatedCustomer = customer;
        if (session.manualCreditMinutes() != null) {
            updatedCustomer = AdjustedSessionTime.settleCredit(session, customer);
            if (!updatedCustomer.equals(customer)) {
                customerRepository.save(updatedCustomer);
            }
        } else if (customer.type() == CustomerType.SUBSCRIBER && subscriptionOfferIds != null && !subscriptionOfferIds.isEmpty()) {
            updatedCustomer = customer.deductMinutes(session.billableMinutes(0));
            customerRepository.save(updatedCustomer);
        }
        return updatedCustomer;
    }

    private Invoice createInvoiceForPaidSession(PaidSessionResult result) {
        List<InvoiceLine> lines = new java.util.ArrayList<>();
        if (result.snapshot().connectionAmount().amount().signum() > 0) {
            lines.add(new InvoiceLine(
                    "Connexion session du " + DateTimeLabelFormatter.format(result.session().startedAt()),
                    1,
                    result.snapshot().connectionAmount(),
                    result.snapshot().connectionAmount()
            ));
        }

        for (Sale sale : result.snapshot().payableSales()) {
            for (SaleLine line : sale.lines()) {
                lines.add(new InvoiceLine(line.label(), line.quantity(), line.unitPrice(), line.totalPrice()));
            }
        }

        if (lines.isEmpty()) {
            lines.add(new InvoiceLine("Reglement de session", 1, Money.of("0"), Money.of("0")));
        }

        Money total = lines.stream().map(InvoiceLine::totalPrice).reduce(Money.of("0"), Money::add);
        return invoiceRepository.save(new Invoice(
                java.util.UUID.randomUUID(),
                null,
                invoiceNumberGenerator.next(),
                result.customer().id(),
                result.customer().name(),
                LocalDateTime.now(),
                InvoiceStatus.ISSUED,
                total,
                lines
        ));
    }

    private List<Sale> salesOfSession(CafeSession session, Customer customer) {
        LocalDateTime referenceTime = session.endedAt() == null ? LocalDateTime.now() : session.endedAt();
        return saleRepository.findByCustomerId(customer.id()).stream()
                .filter(sale -> session.id().value().equals(sale.sessionId())
                        || (sale.sessionId() == null && !sale.soldAt().isBefore(session.startedAt()) && !sale.soldAt().isAfter(referenceTime)))
                .toList();
    }

}
