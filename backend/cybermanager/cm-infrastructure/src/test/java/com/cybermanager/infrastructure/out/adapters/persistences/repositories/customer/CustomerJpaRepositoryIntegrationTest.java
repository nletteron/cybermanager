package com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer;

import com.cybermanager.infrastructure.configurations.persistence.AbstractCybermanagerJpaTest;
import com.cybermanager.infrastructure.out.entities.customer.CustomerJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerJpaRepositoryIntegrationTest extends AbstractCybermanagerJpaTest {

    @Autowired
    private CustomerJpaRepository repository;
    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldSearchCustomersByNameAndTypeOrderedByName() {
        repository.save(customer("Bob", "WALK_IN"));
        repository.save(customer("Alice", "SUBSCRIBER"));

        assertEquals("Alice", repository.findAllByOrderByNameAsc().getFirst().name);
        assertEquals(1, repository.findByNameContainingIgnoreCaseOrderByNameAsc("ali").size());
        assertEquals(1, repository.findByTypeOrderByNameAsc("SUBSCRIBER").size());
        assertEquals(1, repository.findByTypeAndNameContainingIgnoreCaseOrderByNameAsc("SUBSCRIBER", "ali").size());
    }

    @Test
    void shouldReturnEmptyWhenNoCustomerMatches() {
        assertTrue(repository.findByNameContainingIgnoreCaseOrderByNameAsc("missing").isEmpty());
    }

    @Test
    void shouldFindSessionAndPurchaseVisitsOnceWithinTheSelectedDay() {
        var start = LocalDate.of(2026, 12, 31).atStartOfDay();
        var end = start.plusDays(1);
        var alice = repository.save(customer("Alice", "WALK_IN"));
        var bob = repository.save(customer("Bob", "SUBSCRIBER"));
        var eve = repository.save(customer("Eve", "WALK_IN"));
        repository.save(customer("Client sans passage", "WALK_IN"));
        saveSession(alice.id, start);
        saveSale(alice.id, start.plusHours(12));
        saveSale(bob.id, end.minusSeconds(1));
        saveSession(eve.id, start.minusSeconds(1));
        saveSale(eve.id, end);

        assertEquals(List.of("Alice", "Bob"), repository.findByVisitDate(start, end, "", null)
                .stream().map(customer -> customer.name).toList());
        assertEquals(List.of("Alice"), repository.findByVisitDate(start, end, "AL", "WALK_IN")
                .stream().map(customer -> customer.name).toList());
        assertTrue(repository.findByVisitDate(start, end, "AL", "SUBSCRIBER").isEmpty());
        assertEquals(List.of("Eve"), repository.findByVisitDate(end, end.plusDays(1), "", null)
                .stream().map(customer -> customer.name).toList());
    }

    private void saveSession(UUID customerId, LocalDateTime startedAt) {
        var session = new CafeSessionJpaEntity();
        session.id = UUID.randomUUID();
        session.customerId = customerId;
        session.workstation = "PC";
        session.startedAt = startedAt;
        entityManager.persist(session);
    }

    private void saveSale(UUID customerId, LocalDateTime soldAt) {
        var sale = new SaleJpaEntity();
        sale.id = UUID.randomUUID();
        sale.customerId = customerId;
        sale.soldAt = soldAt;
        sale.totalAmount = BigDecimal.ONE;
        sale.type = "PRODUCTS";
        entityManager.persist(sale);
    }

    private CustomerJpaEntity customer(String name, String type) {
        CustomerJpaEntity entity = new CustomerJpaEntity();
        entity.id = UUID.randomUUID();
        entity.name = name;
        entity.type = type;
        entity.status = "ACTIVE";
        entity.remainingMinutes = 0;
        return entity;
    }

}
