package com.cybermanager.application.usecases.session;

import com.cybermanager.application.ApplicationClassContractAssertions;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.RestartSessionsDayCommand;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class RestartSessionsDayUseCaseTest {

    @Test
    void shouldExposeSingleExecuteMethod() {
        ApplicationClassContractAssertions.assertSinglePublicExecuteMethod(RestartSessionsDayUseCase.class);
    }

    @Test
    void shouldMoveTheAdjustedConnectionAmountToDebt() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var pricing = mock(ConnectionPricingRepository.class);
        var debts = mock(DebtRepository.class);
        var customer = Customer.createWalkIn("Client");
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var adjusted = CafeSession.start(customer.id(), "PC", start)
                .stop(start.plusHours(1), new ConnectionPrice(Money.of("60"), Money.of("12")), 0)
                .adjustTime(420, 2);
        when(sessions.findUnpaidForUpdate()).thenReturn(List.of(adjusted));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(pricing.getCurrentRule()).thenReturn(new ConnectionPricingRule(List.of(new ConnectionPricingTier(1, Money.of("1")))));
        var useCase = new RestartSessionsDayUseCase(sessions, customers, pricing, debts, mock(SaleRepository.class));

        assertEquals(1, useCase.execute(new RestartSessionsDayCommand()));
        verify(debts).save(argThat(debt -> debt.amount().equals(Money.of("5"))));
        verify(sessions).save(argThat(closed -> closed.paid() && closed.consumedSeconds() == 420));
    }

}
