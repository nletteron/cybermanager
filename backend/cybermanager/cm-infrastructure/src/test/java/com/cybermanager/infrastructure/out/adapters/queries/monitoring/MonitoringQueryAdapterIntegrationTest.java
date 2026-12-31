package com.cybermanager.infrastructure.out.adapters.queries.monitoring;

import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.infrastructure.configurations.persistence.AbstractCybermanagerJpaTest;
import com.cybermanager.infrastructure.out.entities.customer.CustomerJpaEntity;
import com.cybermanager.infrastructure.out.entities.customer.DebtJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleLineJpaEntity;
import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import({MonitoringQueryAdapter.class, MonitoringVatQuery.class})
class MonitoringQueryAdapterIntegrationTest extends AbstractCybermanagerJpaTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MonitoringQueryAdapter adapter;

    @Test
    void shouldApplyTheSamePeriodToCustomerRowsAndActivity() {
        var start = LocalDateTime.of(2026, 8, 12, 0, 0);
        var endExclusive = start.plusDays(2);
        var alice = customer("Alice");
        var bob = customer("Bob");
        var carol = customer("Carol");
        sale(alice, start, "7.00");
        var unpaidSale = sale(alice, endExclusive.minusSeconds(1), "4.00");
        debt(alice, unpaidSale, endExclusive, "4.00", "OPEN");
        debt(alice, null, start, "2.00", "OPEN");
        debt(alice, null, start.minusSeconds(1), "8.00", "OPEN");
        debt(alice, null, start.plusHours(1), "9.00", "SETTLED");
        sale(alice, endExclusive, "20.00");
        debt(bob, null, endExclusive.minusSeconds(1), "3.00", "OPEN");
        sale(carol, start.minusSeconds(1), "21.00");
        debt(carol, null, endExclusive, "5.00", "OPEN");
        entityManager.flush();
        entityManager.clear();

        var customers = adapter.getDailyCustomers(start, endExclusive, true);
        var activity = adapter.getDailyCustomerActivity(alice, start, endExclusive);

        assertThat(customers).extracting(customer -> customer.name()).containsExactly("Alice", "Bob");
        assertThat(customers.getFirst().purchasesTotal()).isEqualByComparingTo("11.00");
        assertThat(customers.getFirst().debtTotal()).isEqualByComparingTo("2.00");
        assertThat(customers.getFirst().collectedTotal()).isEqualByComparingTo("7.00");
        var collections = customers.getFirst().collections();
        assertThat(collections).hasSize(2);
        assertThat(collections).filteredOn(item -> item.saleId().equals(unpaidSale)).singleElement().satisfies(item -> {
            assertThat(item.saleAmount()).isEqualByComparingTo("4.00");
            assertThat(item.openDebtAmount()).isEqualByComparingTo("4.00");
            assertThat(item.collectedAmount()).isZero();
        });
        assertThat(collections.stream().map(item -> item.collectedAmount()).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(customers.getFirst().collectedTotal());
        assertThat(customers.getLast().debtTotal()).isEqualByComparingTo("3.00");
        assertThat(customers.getLast().collectedTotal()).isZero();
        assertThat(activity.totalDebtCreated()).isEqualByComparingTo("2.00");
        assertThat(activity.totalCollected()).isEqualByComparingTo("7.00");
        assertThat(activity.sales()).extracting(sale -> sale.debt()).containsExactly(true, false);
    }

    @Test
    void shouldSumRecordedVatAndReturnPurchaseLinesInReverseChronologicalOrder() {
        var start = LocalDateTime.of(2026, 8, 12, 0, 0);
        var end = start.plusDays(2);
        var alice = customer("Alice");
        var bob = customer("Bob");
        sale(alice, start, "12.00", "Produits", "PRODUCTS", "2.00");
        var subscriptionId = sale(alice, start.plusHours(1), "22.00", "Abonnement", "SUBSCRIPTION", "2.00");
        debt(alice, subscriptionId, start.plusHours(1), "22.00", "OPEN");
        sale(alice, start.plusHours(2), "6.00", "Temps prépayé", "CONNECTION_TIME", "1.00");
        sale(alice, start.plusHours(3), "4.00", "Ancien achat", "PRODUCTS", null);
        sale(alice, end, "12.00", "Hors période", "PRODUCTS", "2.00");
        var session = new CafeSessionJpaEntity();
        session.id = UUID.randomUUID();
        session.customerId = bob;
        session.workstation = "PC-01";
        session.startedAt = start.minusHours(1);
        session.endedAt = end.minusSeconds(1);
        session.paid = true;
        session.calculatedPrice = new BigDecimal("6.00");
        session.connectionVatAmount = new BigDecimal("1.00");
        entityManager.persist(session);
        entityManager.flush();
        entityManager.clear();

        var customers = adapter.getDailyCustomers(start, end, false);
        var activity = adapter.getVatActivity(start, end);

        assertThat(customers).extracting(customer -> customer.name()).containsExactly("Alice", "Bob");
        assertThat(customers.getFirst().collections()).isEmpty();
        assertThat(customers.getFirst().vatTotal()).isEqualByComparingTo("5.00");
        assertThat(customers.getFirst().missingVatCount()).isEqualTo(1);
        assertThat(customers.getLast().vatTotal()).isEqualByComparingTo("1.00");
        assertThat(activity).extracting(VatActivityView::label)
                .containsExactly("Temps de connexion", "Ancien achat", "Temps prépayé", "Abonnement", "Produits");
        assertThat(activity.get(1).vatAmount()).isNull();
    }

    @Test
    void shouldShowGiftsByOfferDateWithoutCountingThemInMoneyOrVat() {
        var start = LocalDateTime.of(2026, 8, 12, 0, 0);
        var end = start.plusDays(1);
        var alice = customer("Alice");
        var bob = customer("Bob");
        var giftedSale = sale(alice, start, "6.00", "Café", "PRODUCTS", "1.20");
        gift(alice, giftedSale, start, start);
        gift(alice, null, start, end);
        gift(bob, null, start.minusDays(1), end.minusSeconds(1));
        entityManager.flush();
        entityManager.clear();

        var customers = adapter.getDailyCustomers(start, end, true);
        var detail = adapter.getDailyCustomerActivity(alice, start, end);
        var giftOnlyDetail = adapter.getDailyCustomerActivity(bob, start, end);

        assertThat(customers).extracting(customer -> customer.name()).containsExactly("Alice", "Bob");
        assertThat(customers.getFirst().collections()).isEmpty();
        assertThat(customers.getFirst().collectedTotal()).isZero();
        assertThat(detail.sales()).isEmpty();
        assertThat(detail.gifts()).extracting(gift -> gift.offeredAt()).containsExactly(start);
        assertThat(detail.gifts().getFirst().amount()).isEqualByComparingTo("6.00");
        assertThat(giftOnlyDetail.gifts()).extracting(gift -> gift.offeredAt()).containsExactly(end.minusSeconds(1));
        assertThat(adapter.getVatActivity(start, end)).isEmpty();
    }

    private UUID customer(String name) {
        var customer = new CustomerJpaEntity();
        customer.id = UUID.randomUUID();
        customer.name = name;
        customer.type = "WALK_IN";
        customer.status = "ACTIVE";
        entityManager.persist(customer);
        return customer.id;
    }

    private UUID sale(UUID customerId, LocalDateTime soldAt, String amount) {
        return sale(customerId, soldAt, amount, "Produit", "PRODUCTS", null);
    }

    private UUID sale(UUID customerId, LocalDateTime soldAt, String amount, String label, String type, String vatAmount) {
        var sale = new SaleJpaEntity();
        sale.id = UUID.randomUUID();
        sale.customerId = customerId;
        sale.type = type;
        sale.soldAt = soldAt;
        sale.totalAmount = new BigDecimal(amount);
        var line = new SaleLineJpaEntity();
        line.label = label;
        line.quantity = 1;
        line.unitPrice = sale.totalAmount;
        line.totalPrice = sale.totalAmount;
        line.vatAmount = vatAmount == null ? null : new BigDecimal(vatAmount);
        line.sale = sale;
        sale.lines.add(line);
        entityManager.persist(sale);
        return sale.id;
    }

    private void debt(UUID customerId, UUID saleId, LocalDateTime createdAt, String amount, String status) {
        var debt = new DebtJpaEntity();
        debt.id = UUID.randomUUID();
        debt.customerId = customerId;
        debt.saleId = saleId;
        debt.createdAt = createdAt;
        debt.label = "Dette";
        debt.amount = new BigDecimal(amount);
        debt.status = status;
        entityManager.persist(debt);
    }

    private void gift(UUID customerId, UUID saleId, LocalDateTime createdAt, LocalDateTime offeredAt) {
        var gift = new DebtJpaEntity();
        gift.id = UUID.randomUUID();
        gift.customerId = customerId;
        gift.saleId = saleId;
        gift.createdAt = createdAt;
        gift.settledAt = offeredAt;
        gift.label = "Cadeau";
        gift.amount = new BigDecimal("6.00");
        gift.status = "GIFT";
        entityManager.persist(gift);
    }

}
