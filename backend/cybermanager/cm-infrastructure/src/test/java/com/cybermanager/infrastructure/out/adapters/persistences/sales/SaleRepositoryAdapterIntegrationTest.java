package com.cybermanager.infrastructure.out.adapters.persistences.sales;

import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.infrastructure.configurations.persistence.AbstractCybermanagerJpaTest;
import com.cybermanager.infrastructure.out.adapters.persistences.customer.DebtRepositoryAdapter;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaleRepositoryAdapterIntegrationTest extends AbstractCybermanagerJpaTest {

    @Autowired
    private SaleRepositoryAdapter adapter;

    @Autowired
    private DebtRepositoryAdapter debts;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSaveFindQueryAndDeleteSalesWithLines() {
        CustomerId deletedCustomer = CustomerId.newId();
        CustomerId keptCustomer = CustomerId.newId();
        UUID sessionId = UUID.randomUUID();
        Sale deletedSale = Sale.create(deletedCustomer, sessionId, SaleType.CONNECTION_TIME, LocalDateTime.parse("2026-08-12T09:00:00"), List.of(saleLine("1h", "4.00")), Money.of("4.00"));
        var coffee = new SaleLine("Cafe", 1, Money.of("1.20"), Money.of("1.20"), Money.of("0.20"));
        Sale keptSale = Sale.create(keptCustomer, SaleType.PRODUCTS, LocalDateTime.parse("2026-08-12T10:00:00"), List.of(coffee), Money.of("1.20"));

        var saved = adapter.save(deletedSale);
        adapter.save(keptSale);
        assertEquals(2, adapter.findByDay(LocalDate.of(2026, 8, 12)).size());

        adapter.deleteByCustomerIds(List.of(deletedCustomer));

        assertTrue(adapter.findById(saved.id()).isEmpty());
        assertEquals(1, adapter.findByCustomerIds(List.of(deletedCustomer, keptCustomer)).size());
        assertEquals(keptCustomer, adapter.findByCustomerId(keptCustomer).getFirst().customerId());
        assertEquals(Money.of("0.20"), adapter.findById(keptSale.id()).orElseThrow().lines().getFirst().vatAmount());
    }

    @Test
    void shouldReturnEmptyWhenSaleDoesNotExist() {
        assertTrue(adapter.findById(SaleId.newId()).isEmpty());
        assertTrue(adapter.findByCustomerId(CustomerId.newId()).isEmpty());
    }

    @Test
    void shouldRecordWhichSettlementExcludesTheSaleWithoutChangingItsOriginalVat() {
        var customer = CustomerId.newId();
        var session = SessionId.newId();
        var date = LocalDateTime.of(2026, 8, 12, 12, 0);
        var coffee = new SaleLine("Café", 1, Money.of("3"), Money.of("3"), Money.of("0.60"));
        var excluded = adapter.save(Sale.create(customer, session.value(), SaleType.PRODUCTS, date, List.of(coffee), Money.of("3")));
        var unchanged = adapter.save(Sale.create(customer, session.value(), SaleType.PRODUCTS, date, List.of(coffee), Money.of("3")));

        adapter.excludeFromVat(List.of(excluded.id()), session);
        entityManager.clear();

        var saved = adapter.findById(excluded.id()).orElseThrow();
        assertEquals(session.value(), saved.vatExemptSessionId());
        assertEquals(Money.of("0.60"), saved.lines().getFirst().vatAmount());
        assertNull(adapter.findById(unchanged.id()).orElseThrow().vatExemptSessionId());
    }

    @Test
    void shouldExcludeAGiftFromSalesQueriesAndKeepItsSubscriptionLabel() {
        var customer = CustomerId.newId();
        var time = LocalDateTime.of(2026, 8, 12, 12, 0);
        var gift = adapter.save(Sale.create(customer, SaleType.SUBSCRIPTION, time,
                List.of(saleLine("Forfait 1h", "6.00")), Money.of("6.00")));
        var paid = adapter.save(Sale.create(customer, SaleType.PRODUCTS, time.plusMinutes(1),
                List.of(saleLine("Cafe", "3.00")), Money.of("3.00")));

        debts.save(DebtRecord.giftForSale(gift, time.plusMinutes(2)));
        entityManager.flush();
        entityManager.clear();

        assertTrue(adapter.findById(gift.id()).isEmpty());
        assertEquals(List.of(paid.id()), adapter.findByDay(time.toLocalDate()).stream().map(Sale::id).toList());
        assertEquals(List.of(paid.id()), adapter.findByCustomerId(customer).stream().map(Sale::id).toList());
        assertEquals(List.of(paid.id()), adapter.findByCustomerIds(List.of(customer)).stream().map(Sale::id).toList());
        assertEquals(gift.id(), adapter.findLatestSubscription(customer).orElseThrow().id());
    }

}
