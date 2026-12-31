package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.AdjustedSessionTime;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.views.session.SessionView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer;
import com.cybermanager.domain.commands.session.PaySessionCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferId;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class PaySessionUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(PaySessionUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final CustomerRepository customerRepository;
    private final ConnectionPricingRepository connectionPricingRepository;
    private final DebtRepository debtRepository;
    private final SaleRepository saleRepository;
    private final SubscriptionOfferRepository subscriptionOfferRepository;

    public PaySessionUseCase(
            CafeSessionRepository sessionRepository,
            CustomerRepository customerRepository,
            ConnectionPricingRepository connectionPricingRepository,
            DebtRepository debtRepository,
            SaleRepository saleRepository,
            SubscriptionOfferRepository subscriptionOfferRepository
    ) {

        this.sessionRepository = sessionRepository;
        this.customerRepository = customerRepository;
        this.connectionPricingRepository = connectionPricingRepository;
        this.debtRepository = debtRepository;
        this.saleRepository = saleRepository;
        this.subscriptionOfferRepository = subscriptionOfferRepository;
    }

    public SessionView execute(PaySessionCommand command) {
        LOGGER.info("Paying stopped session sessionId={} amountPaid={} withoutVat={} gift={}",
                command.sessionId(), command.amountPaid(), command.withoutVat(), command.gift());
        var result = settleSession(command);
        return toView(result.session(), result.customer());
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

    private SessionView toView(CafeSession session, Customer customer) {
        LocalDateTime referenceTime = session.endedAt() == null ? LocalDateTime.now() : session.endedAt();
        int consumedSeconds = session.endedAt() == null ? session.consumedSecondsUntil(referenceTime) : session.consumedSeconds();
        int consumedMinutes = session.endedAt() == null ? session.consumedMinutesUntil(referenceTime) : Math.max(0, (session.consumedSeconds() + 59) / 60);
        var snapshot = computeFinancialSnapshot(session, customer);
        LOGGER.debug(
                "Session financial snapshot sessionId={} customerId={} customerType={} consumedMinutes={} purchases={} payablePurchases={} openDebt={} totalDue={} totalPaid={}",
                session.id().value(),
                customer.id().value(),
                customer.type(),
                consumedMinutes,
                snapshot.purchasesAmount().amount(),
                snapshot.payablePurchasesAmount(),
                snapshot.openDebtAmount().amount(),
                snapshot.totalAmountDue().amount(),
                snapshot.totalPaidAmount().amount(),
                session.manualCreditMinutes(),
                null
        );
        return new SessionView(
                session.id().value(),
                customer.id().value(),
                customer.name(),
                customer.type().name(),
                customer.remainingMinutes(),
                computeDisplayRemainingMinutes(session, customer),
                session.workstation(),
                session.startedAt(),
                session.endedAt(),
                session.paused(),
                session.paid(),
                consumedSeconds,
                consumedMinutes,
                snapshot.connectionAmount().amount(),
                snapshot.purchasesAmount().amount(),
                snapshot.openDebtAmount().amount(),
                snapshot.totalAmountDue().amount(),
                snapshot.totalPaidAmount().amount()
        );
    }

    private int computeDisplayRemainingMinutes(CafeSession session, Customer customer) {
        int result = customer.remainingMinutes();

        if (customer.type() == CustomerType.SUBSCRIBER && session.endedAt() != null && !session.paid()) {
            int compensatedMinutes = saleRepository.findByCustomerId(customer.id()).stream()
                    .filter(sale -> sale.type() == SaleType.SUBSCRIPTION)
                    .filter(sale -> session.id().value().equals(sale.sessionId()))
                    .filter(sale -> !sale.soldAt().isBefore(session.endedAt()))
                    .mapToInt(this::subscriptionIncludedMinutes)
                    .sum();
            int retroConsumedMinutes = Math.min(compensatedMinutes, Math.max(0, (session.consumedSeconds() + 59) / 60));
            result = Math.max(0, customer.remainingMinutes() - retroConsumedMinutes);
        }

        return result;
    }

    private int subscriptionIncludedMinutes(Sale sale) {
        return sale.lines().stream()
                .mapToInt(line -> findIncludedMinutes(line.label()))
                .sum();
    }

    private int findIncludedMinutes(String offerLabel) {
        var activeMatch = subscriptionOfferRepository == null ? List.<com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer>of()
                : subscriptionOfferRepository.search(offerLabel, SubscriptionOfferStatus.ACTIVE);
        var activeExact = activeMatch.stream()
                .filter(offer -> offer.name().equalsIgnoreCase(offerLabel))
                .findFirst();
        int result;

        if (activeExact.isPresent()) {
            result = activeExact.get().includedMinutes();
        } else if (subscriptionOfferRepository == null) {
            result = 0;
        } else {
            result = subscriptionOfferRepository.search(offerLabel, SubscriptionOfferStatus.INACTIVE).stream()
                    .filter(offer -> offer.name().equalsIgnoreCase(offerLabel))
                    .findFirst()
                    .map(SubscriptionOffer::includedMinutes)
                    .orElse(0);
        }

        return result;
    }

    private SessionFinancialSnapshot computeFinancialSnapshot(CafeSession session, Customer customer) {
        LocalDateTime referenceTime = session.endedAt() == null ? LocalDateTime.now() : session.endedAt();
        int consumedMinutes = session.endedAt() == null ? session.consumedMinutesUntil(referenceTime) : Math.max(0, (session.consumedSeconds() + 59) / 60);
        var connectionPrice = new ConnectionPrice(session.calculatedPrice(), session.connectionVatAmount());
        if (!session.paid() && session.manualCreditMinutes() != null) {
            connectionPrice = AdjustedSessionTime.quote(session, customer, connectionPricingRepository);
        } else if (session.active() && customer.type() == CustomerType.WALK_IN) {
            connectionPrice = connectionPricingRepository.getCurrentRule().quoteForMinutes(consumedMinutes);
        } else if (!session.paid() && customer.type() == CustomerType.SUBSCRIBER) {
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

    private PaidSessionResult settleSession(PaySessionCommand command) {
        var sessionId = new SessionId(command.sessionId());
        var session = sessionRepository.findByIdForUpdate(sessionId)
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

        customer = applyPaymentSubscriptionOffers(session, customer, command.subscriptionOfferIds(),
                command.createSubscriptionDebt() && !command.gift(), command.withoutVat() || command.gift());

        SessionFinancialSnapshot snapshot = computeFinancialSnapshot(session, customer);
        customer = deductRetroactiveSubscriptionMinutes(session, customer, command.subscriptionOfferIds());
        LocalDateTime settledAt = LocalDateTime.now();
        CafeSession paidSession;
        if (command.gift()) {
            recordGift(session, customer, snapshot, settledAt);
            paidSession = sessionRepository.save(session.offer(settledAt));
        } else {
            paidSession = recordPayment(command, session, customer, snapshot, settledAt);
        }
        return new PaidSessionResult(customer, paidSession, snapshot);
    }

    private void recordGift(CafeSession session, Customer customer, SessionFinancialSnapshot snapshot, LocalDateTime settledAt) {
        for (Sale sale : snapshot.payableSales()) {
            debtRepository.save(DebtRecord.giftForSale(sale, settledAt));
        }
        if (snapshot.connectionAmount().amount().signum() > 0) {
            debtRepository.save(DebtRecord.create(customer.id(), sessionDebtLabel(customer.type(), session.startedAt()),
                    snapshot.connectionAmount(), settledAt).offer(settledAt));
        }
        LOGGER.info("Session offered sessionId={} customerId={}", session.id().value(), customer.id().value());
    }

    private CafeSession recordPayment(PaySessionCommand command, CafeSession session, Customer customer,
                                      SessionFinancialSnapshot snapshot, LocalDateTime settledAt) {
        BigDecimal paid = command.amountPaid() == null ? BigDecimal.ZERO : command.amountPaid().max(BigDecimal.ZERO);
        BigDecimal expected = snapshot.totalAmountDue().amount();
        BigDecimal remainingAmount = expected.subtract(paid).max(BigDecimal.ZERO);

        if (remainingAmount.signum() > 0) {
            debtRepository.save(DebtRecord.create(
                    customer.id(),
                    sessionDebtLabel(customer.type(), session.startedAt()),
                    new Money(remainingAmount),
                    settledAt
            ));
            LOGGER.info("Remaining session amount moved to debt sessionId={} customerId={} remainingAmount={}", session.id().value(), customer.id().value(), remainingAmount);
        }

        if (command.withoutVat()) {
            saleRepository.excludeFromVat(snapshot.payableSales().stream().map(Sale::id).toList(), session.id());
        }
        var paidSession = sessionRepository.save(session.settle(snapshot.connectionAmount(), snapshot.connectionVatAmount(), settledAt, command.withoutVat()));
        LOGGER.info("Session marked as paid sessionId={} customerId={} expectedAmount={} paidAmount={}", paidSession.id().value(), customer.id().value(), expected, paid);
        return paidSession;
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

}
