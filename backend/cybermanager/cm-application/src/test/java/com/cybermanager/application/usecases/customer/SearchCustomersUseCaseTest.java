package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.ApplicationClassContractAssertions;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.queries.customer.SearchCustomersQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class SearchCustomersUseCaseTest {

    @Test
    void shouldExposeSingleExecuteMethod() {
        ApplicationClassContractAssertions.assertSinglePublicExecuteMethod(SearchCustomersUseCase.class);
    }

    @Test
    void shouldLoadOnlyDatedCustomersAndSumTheirOpenDebtsInOneRead() {
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);
        var alice = Customer.createWalkIn("Alice");
        var date = LocalDate.of(2026, 12, 31);
        var debt = DebtRecord.create(alice.id(), "Dette ouverte", Money.of("2"), date.minusDays(1).atStartOfDay());
        var other = DebtRecord.create(alice.id(), "Autre dette", Money.of("3"), date.atStartOfDay());
        var settled = DebtRecord.create(alice.id(), "Dette réglée", Money.of("10"), date.minusDays(1).atStartOfDay())
                .settle(date.atStartOfDay(), null);
        when(customers.searchByVisitDate("ali", CustomerType.WALK_IN, date)).thenReturn(List.of(alice));
        when(debts.findByCustomerIds(List.of(alice.id()))).thenReturn(List.of(debt, other, settled));

        var result = new SearchCustomersUseCase(customers, debts).execute(new SearchCustomersQuery("ali", "WALK_IN", date));

        assertEquals(1, result.size());
        assertEquals(new BigDecimal("5.00"), result.getFirst().openDebtAmount());
        verify(customers, never()).search(any(), any());
        verify(debts).findByCustomerIds(List.of(alice.id()));
    }

    @Test
    void shouldKeepTheUndatedSearchAndSkipDebtReadsForEmptyResults() {
        var customers = mock(CustomerRepository.class);
        var debts = mock(DebtRepository.class);

        assertTrue(new SearchCustomersUseCase(customers, debts).execute(new SearchCustomersQuery("ali", null, null)).isEmpty());

        verify(customers).search("ali", null);
        verifyNoInteractions(debts);
    }

}
