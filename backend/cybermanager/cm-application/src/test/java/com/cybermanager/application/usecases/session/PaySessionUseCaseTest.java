package com.cybermanager.application.usecases.session;

import com.cybermanager.application.ApplicationClassContractAssertions;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer;
import com.cybermanager.domain.commands.session.PaySessionCommand;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PaySessionUseCaseTest {

    @Test
    void shouldExposeSingleExecuteMethod() {
        ApplicationClassContractAssertions.assertSinglePublicExecuteMethod(PaySessionUseCase.class);
    }

    @Test
    void shouldSettleTheAdjustedDurationAndRestoreUnusedSubscriberMinutes() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);
        var customer = Customer.createWalkIn("Client").addSubscriptionMinutes(10);
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var zero = Money.of("0");
        var adjusted = CafeSession.start(customer.id(), "PC", start)
                .stop(start.plusHours(1), new ConnectionPrice(zero, zero), 60)
                .adjustTime(3000, 5);
        when(sessions.findByIdForUpdate(adjusted.id())).thenReturn(Optional.of(adjusted));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        var useCase = new PaySessionUseCase(sessions, customers, mock(ConnectionPricingRepository.class),
                debts, mock(SaleRepository.class), mock(SubscriptionOfferRepository.class));

        var view = useCase.execute(new PaySessionCommand(adjusted.id().value(), BigDecimal.ZERO, List.of(), false));

        assertEquals(3000, view.consumedSeconds());
        assertEquals(25, view.displayRemainingMinutes());
        verify(customers).save(customer.withRemainingMinutes(25));
        verify(debts, never()).save(any());
    }

    @Test
    void shouldExcludeOnlyTheSessionAndItsPayablePurchasesFromVat() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);
        var sales = mock(SaleRepository.class);
        var customer = Customer.createWalkIn("Jean");
        var start = LocalDateTime.of(2026, 12, 30, 10, 0);
        var session = CafeSession.start(customer.id(), "SESSION", start)
                .stop(start.plusHours(1), new ConnectionPrice(Money.of("10"), Money.of("2")));
        var line = SaleLine.withVatRate("Café", 1, Money.of("3"), Money.of("3"), new BigDecimal("20"));
        var payable = Sale.create(customer.id(), session.id().value(), SaleType.PRODUCTS, start.plusMinutes(5), List.of(line), line.totalPrice());
        var separateDebt = Sale.create(customer.id(), session.id().value(), SaleType.PRODUCTS, start.plusMinutes(8), List.of(line), line.totalPrice());
        var debt = DebtRecord.createForSale(customer.id(), "Café", line.totalPrice(), start.plusMinutes(8), separateDebt.id().value());
        when(sessions.findByIdForUpdate(session.id())).thenReturn(Optional.of(session));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(sales.findByCustomerId(customer.id())).thenReturn(List.of(payable, separateDebt));
        when(debts.findByCustomerId(customer.id())).thenReturn(List.of(debt));
        var useCase = new PaySessionUseCase(sessions, customers, mock(ConnectionPricingRepository.class),
                debts, sales, mock(SubscriptionOfferRepository.class));

        var result = useCase.execute(new PaySessionCommand(session.id().value(), new BigDecimal("13.00"), List.of(), false, true));

        assertEquals(new BigDecimal("13.00"), result.totalPaidAmount());
        verify(sales).excludeFromVat(List.of(payable.id()), session.id());
        verify(sessions).save(argThat(paid -> paid.vatExempt() && paid.paid() && Money.of("0").equals(paid.connectionVatAmount())));
    }

    @Test
    void shouldCreateAnExemptSubscriptionSaleWhenTheSettlementMovesItToDebt() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);
        var sales = mock(SaleRepository.class);
        var offers = mock(SubscriptionOfferRepository.class);
        var customer = Customer.createWalkIn("Jean").addSubscriptionMinutes(60);
        var start = LocalDateTime.of(2026, 12, 30, 10, 0);
        var session = CafeSession.start(customer.id(), "SESSION", start)
                .stop(start.plusMinutes(5), new ConnectionPrice(Money.of("0"), Money.of("0")));
        var offer = SubscriptionOffer.create("Forfait", Money.of("5"), 60, new BigDecimal("20"));
        when(sessions.findByIdForUpdate(session.id())).thenReturn(Optional.of(session));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(offers.findById(offer.id())).thenReturn(Optional.of(offer));
        when(sales.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new PaySessionUseCase(sessions, customers, mock(ConnectionPricingRepository.class), debts, sales, offers);

        useCase.execute(new PaySessionCommand(session.id().value(), BigDecimal.ZERO, List.of(offer.id().value()), true, true));

        verify(sales).save(argThat(sale -> session.id().value().equals(sale.vatExemptSessionId())
                && Money.of("0").equals(sale.lines().getFirst().vatAmount())));
        verify(debts).save(argThat(debt -> debt.saleId() != null && offer.price().equals(debt.amount())));
    }

    @Test
    void shouldSettleAnOfferedSessionAtZeroAndRecordConnectionAndPurchaseGifts() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);
        var sales = mock(SaleRepository.class);
        var customer = Customer.createWalkIn("Jean");
        var start = LocalDateTime.of(2026, 12, 30, 10, 0);
        var session = CafeSession.start(customer.id(), "SESSION", start)
                .stop(start.plusHours(1), new ConnectionPrice(Money.of("10"), Money.of("2")));
        var line = SaleLine.withVatRate("Cafe", 1, Money.of("3"), Money.of("3"), new BigDecimal("20"));
        var purchase = Sale.create(customer.id(), session.id().value(), SaleType.PRODUCTS, start.plusMinutes(5), List.of(line), line.totalPrice());
        var previousDebt = DebtRecord.create(customer.id(), "Dette précédente", Money.of("4"), start.minusDays(1));
        when(sessions.findByIdForUpdate(session.id())).thenReturn(Optional.of(session));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(sales.findByCustomerId(customer.id())).thenReturn(List.of(purchase)).thenReturn(List.of());
        when(debts.findByCustomerId(customer.id())).thenReturn(List.of(previousDebt));
        var useCase = new PaySessionUseCase(sessions, customers, mock(ConnectionPricingRepository.class),
                debts, sales, mock(SubscriptionOfferRepository.class));

        var result = useCase.execute(new PaySessionCommand(session.id().value(), null, List.of(), false, false, true));

        assertEquals(0, result.totalPaidAmount().signum());
        assertEquals(new BigDecimal("4.00"), result.openDebtAmount());
        verify(debts, times(2)).save(argThat(debt -> debt.status() == DebtStatus.GIFT));
        verify(debts).save(argThat(debt -> purchase.id().value().equals(debt.saleId()) && Money.of("3").equals(debt.amount())));
        verify(debts).save(argThat(debt -> debt.saleId() == null && Money.of("10").equals(debt.amount())));
        verify(sessions).save(argThat(paid -> paid.gifted() && paid.paid() && paid.connectionVatAmount().amount().signum() == 0));
    }

}
