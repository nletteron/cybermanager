package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.SessionViewService;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.AdjustSessionTimeCommand;
import com.cybermanager.domain.commands.session.PaySessionCommand;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AdjustSessionTimeUseCaseTest {

    private final CafeSessionRepository sessions = mock(CafeSessionRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final ConnectionPricingRepository pricing = mock(ConnectionPricingRepository.class);
    private final DebtRepository debts = mock(DebtRepository.class);
    private final SaleRepository sales = mock(SaleRepository.class);
    private final SubscriptionOfferRepository offers = mock(SubscriptionOfferRepository.class);
    private final SessionViewService views = new SessionViewService(customers, pricing, debts, sales, offers);
    private final AdjustSessionTimeUseCase useCase = new AdjustSessionTimeUseCase(sessions, customers, pricing, views);

    @Test
    void shouldIncreaseAndDecreaseTheStoredBalanceAndKeepItThroughPayment() {
        var customer = Customer.createWalkIn("Client").addSubscriptionMinutes(20);
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var stopped = CafeSession.start(customer.id(), "PC", start)
                .stop(start.plusMinutes(20), new ConnectionPrice(Money.of("0"), Money.of("0")), 20);
        when(sessions.findByIdForUpdate(stopped.id())).thenReturn(Optional.of(stopped));
        when(customers.findById(customer.id())).thenReturn(
                Optional.of(customer), Optional.of(customer.withRemainingMinutes(60)), Optional.of(customer.withRemainingMinutes(45)));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var increased = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), null, 60));
        var decreased = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), null, 45));
        var pay = new PaySessionUseCase(sessions, customers, pricing, debts, sales, offers);
        var paid = pay.execute(new PaySessionCommand(stopped.id().value(), BigDecimal.ZERO, List.of(), false));

        assertEquals(60, increased.remainingMinutes());
        assertEquals(45, decreased.remainingMinutes());
        assertEquals(45, paid.remainingMinutes());
        assertEquals(1200, decreased.consumedSeconds());
        verify(customers).save(customer.withRemainingMinutes(60));
        verify(customers).save(customer.withRemainingMinutes(45));
        verify(customers, times(2)).save(any());
    }

    @Test
    void shouldSaveTheNewDurationAndRepriceWithoutRecordingAManualCredit() {
        var customer = Customer.createWalkIn("Client");
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var stopped = CafeSession.start(customer.id(), "PC", start)
                .stop(start.plusMinutes(20), new ConnectionPrice(Money.of("20"), Money.of("0")), 0);
        var price = new ConnectionPrice(Money.of("16"), null);
        var shortened = stopped.correctTime(901, 0, price, null);
        when(sessions.findByIdForUpdate(stopped.id())).thenReturn(Optional.of(stopped), Optional.of(shortened));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(pricing.getCurrentRule()).thenReturn(new ConnectionPricingRule(List.of(new ConnectionPricingTier(1, Money.of("1")))));

        var adjusted = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), 901, null));
        var extended = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), 1260, null));

        assertNull(adjusted.manualCreditMinutes());
        assertEquals(16, adjusted.billableMinutes());
        assertEquals(new BigDecimal("16.00"), adjusted.totalAmountDue());
        assertEquals(stopped.endedAt(), adjusted.endedAt());
        assertEquals(new BigDecimal("21.00"), extended.totalAmountDue());
        verify(sessions).save(shortened);
        verify(sessions).save(stopped.correctTime(1260, 0, new ConnectionPrice(Money.of("21"), null), null));
    }

    @Test
    void shouldRestoreOrDebitCreditImmediatelyWhenChangingTheDuration() {
        var customer = Customer.createWalkIn("Client").addSubscriptionMinutes(20);
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var zero = new ConnectionPrice(Money.of("0"), Money.of("0"));
        var stopped = CafeSession.start(customer.id(), "PC", start).stop(start.plusMinutes(20), zero, 20);
        var shortened = stopped.correctTime(900, 15, zero, null);
        when(sessions.findByIdForUpdate(stopped.id())).thenReturn(Optional.of(stopped), Optional.of(shortened));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer), Optional.of(customer.withRemainingMinutes(25)));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var reduced = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), 900, null));
        var increased = useCase.execute(new AdjustSessionTimeCommand(stopped.id().value(), 1500, null));

        assertEquals(25, reduced.remainingMinutes());
        assertEquals(15, increased.remainingMinutes());
        verify(customers).save(customer.withRemainingMinutes(25));
        verify(customers).save(customer.withRemainingMinutes(15));
    }

    @Test
    void shouldRejectAnActiveOrPaidSessionWithoutSaving() {
        var active = CafeSession.start(Customer.createWalkIn("Client").id(), "PC", LocalDateTime.now());
        var paid = active.stop(active.startedAt().plusHours(1), Money.of("10"), true);
        when(sessions.findByIdForUpdate(active.id())).thenReturn(Optional.of(active), Optional.of(paid));
        var command = new AdjustSessionTimeCommand(active.id().value(), 0, null);

        assertEquals("SESSION_NOT_STOPPED", assertThrows(BusinessException.class, () -> useCase.execute(command)).code());
        assertEquals("SESSION_ALREADY_PAID", assertThrows(BusinessException.class, () -> useCase.execute(command)).code());
        verify(sessions, never()).save(any());
    }

}
