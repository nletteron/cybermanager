package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.session.SessionView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer;
import com.cybermanager.domain.commands.session.StopSessionCommand;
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
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.shared.Money;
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
public class StopSessionUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(StopSessionUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final CustomerRepository customerRepository;
    private final ConnectionPricingRepository connectionPricingRepository;
    private final DebtRepository debtRepository;
    private final SaleRepository saleRepository;
    private final SubscriptionOfferRepository subscriptionOfferRepository;

    public StopSessionUseCase(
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

    public SessionView execute(StopSessionCommand command) {
        LOGGER.info("Stopping session sessionId={}", command.sessionId());
        var session = sessionRepository.findById(new SessionId(command.sessionId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
        if (session.endedAt() != null) {
            LOGGER.warn("Stop rejected because session is already stopped sessionId={}", command.sessionId());
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_STOPPED, "Session is already stopped");
        }
        var customer = customerRepository.findById(session.customerId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));

        LocalDateTime stoppedAt = LocalDateTime.now();
        ConnectionPrice price = new ConnectionPrice(Money.of("0"), Money.of("0"));
        int debitedMinutes = 0;
        if (customer.type() == CustomerType.WALK_IN) {
            ConnectionPricingRule pricing = connectionPricingRepository.getCurrentRule();
            int minutes = session.consumedMinutesUntil(stoppedAt);
            price = pricing.quoteForMinutes(minutes);
            LOGGER.debug("Walk-in session pricing computed sessionId={} customerId={} consumedMinutes={} price={}", session.id().value(), customer.id().value(), minutes, price.grossPrice().amount());
        } else {
            int consumedMinutes = session.consumedMinutesUntil(stoppedAt);
            int availableMinutes = customer.remainingMinutes();
            debitedMinutes = Math.min(consumedMinutes, availableMinutes);
            int overtimeMinutes = Math.max(0, consumedMinutes - availableMinutes);
            if (overtimeMinutes > 0) {
                ConnectionPricingRule pricing = connectionPricingRepository.getCurrentRule();
                price = pricing.quoteForMinutes(overtimeMinutes);
                LOGGER.debug(
                        "Subscriber overtime pricing computed sessionId={} customerId={} availableMinutes={} consumedMinutes={} overtimeMinutes={} price={}",
                        session.id().value(),
                        customer.id().value(),
                        availableMinutes,
                        consumedMinutes,
                        overtimeMinutes,
                        price.grossPrice().amount()
                );
            }
            customer = customerRepository.save(customer.deductMinutes(consumedMinutes));
            LOGGER.debug("Subscriber minutes deducted customerId={} consumedMinutes={} remainingMinutes={}", customer.id().value(), consumedMinutes, customer.remainingMinutes());
        }

        var stoppedSession = sessionRepository.save(session.stop(stoppedAt, price, debitedMinutes));
        LOGGER.info("Session stopped sessionId={} customerId={} paid=false calculatedPrice={}", stoppedSession.id().value(), customer.id().value(), price.grossPrice().amount());
        return toView(stoppedSession, customer);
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
                snapshot.totalPaidAmount().amount()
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
        Money connectionAmount = session.calculatedPrice();
        if (customer.type() == CustomerType.WALK_IN) {
            if (session.endedAt() == null) {
                connectionAmount = connectionPricingRepository.getCurrentRule().priceForMinutes(consumedMinutes);
            }
        } else {
            int overtimeMinutes = Math.max(0, consumedMinutes - customer.remainingMinutes());
            Money recomputedAmount = overtimeMinutes > 0
                    ? connectionPricingRepository.getCurrentRule().priceForMinutes(overtimeMinutes)
                    : Money.of("0");
            connectionAmount = session.endedAt() == null
                    ? recomputedAmount
                    : new Money(session.calculatedPrice().amount().min(recomputedAmount.amount()));
        }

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
        BigDecimal payablePurchasesAmount = salesOfSession.stream()
                .filter(sale -> allOpenDebts.stream().noneMatch(debt ->
                        debt.isForSale(sale.id())))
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
                new Money(payablePurchasesAmount.add(paidConnectionAmount))
        );
    }

}
