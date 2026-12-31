package com.cybermanager.infrastructure.out.adapters.queries.monitoring;

import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.domain.businessobjects.catalog.Category;
import com.cybermanager.domain.businessobjects.catalog.Product;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer;
import com.cybermanager.domain.ports.catalog.CategoryRepository;
import com.cybermanager.domain.ports.catalog.ProductRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.infrastructure.configurations.persistence.AbstractCybermanagerJpaTest;
import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleLineJpaEntity;
import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(MonitoringVatQuery.class)
class MonitoringVatQueryIntegrationTest extends AbstractCybermanagerJpaTest {

    @Autowired
    private MonitoringVatQuery query;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private ProductRepository products;
    @Autowired
    private SubscriptionOfferRepository offers;
    @Autowired
    private ConnectionPricingRepository pricing;

    @Test
    void shouldRecoverTheVatOfPastPurchasesWithTheConfiguredRatesAndOriginalPrices() {
        var purchasedAt = LocalDateTime.of(2026, 8, 12, 12, 0);
        var customer = UUID.randomUUID();
        var category = categories.save(Category.create("Boissons", "Boissons chaudes", new BigDecimal("5.50")));
        products.save(Product.create("Café", Money.of("2.50"), category.id(), category.name(), ""));
        offers.save(SubscriptionOffer.create("Forfait", Money.of("25.00"), 60, new BigDecimal("20.00")));
        pricing.save(new ConnectionPricingRule(List.of(new ConnectionPricingTier(30, Money.of("3.00"), new BigDecimal("5.50")))));

        var product = sale(customer, purchasedAt, "PRODUCTS", "Café", "4.00", null);
        var offer = sale(customer, purchasedAt, "SUBSCRIPTION", "Forfait", "12.00", null);
        var time = sale(customer, purchasedAt, "CONNECTION_TIME", "Connection time 30 min", "2.00", null);
        var savedVat = sale(customer, purchasedAt, "PRODUCTS", "Café", "4.00", "0.80");
        var missingOffer = sale(customer, purchasedAt, "SUBSCRIPTION", "Ancienne offre", "8.00", null);
        var session = new CafeSessionJpaEntity();
        session.customerId = customer;
        session.calculatedPrice = new BigDecimal("4.50");
        session.consumedMinutes = 83;
        session.endedAt = purchasedAt;

        var activity = query.activity(List.of(product, offer, time, savedVat, missingOffer), List.of(session), true).toList();

        assertThat(activity).extracting(VatActivityView::vatAmount)
                .containsExactly(new BigDecimal("0.22"), new BigDecimal("2.40"), new BigDecimal("0.11"),
                        new BigDecimal("0.80"), null, new BigDecimal("0.25"));
        assertThat(activity).extracting(VatActivityView::reconstructed).containsExactly(true, true, true, false, false, true);
        assertThat(activity).extracting(VatActivityView::category).containsExactly("Boissons", null, null, "Boissons", null, null);
        assertThat(activity).extracting(VatActivityView::purchaseType)
                .containsExactly("PRODUCTS", "SUBSCRIPTION", "CONNECTION_TIME", "PRODUCTS", "SUBSCRIPTION", "CONNECTION_TIME");
        assertThat(activity.getLast().purchasedAt()).isEqualTo(purchasedAt);
    }

    @Test
    void shouldOnlyReportPurchasesAndSessionsThatRemainSubjectToVat() {
        var purchasedAt = LocalDateTime.of(2026, 8, 12, 12, 0);
        var customer = UUID.randomUUID();
        var excluded = sale(customer, purchasedAt, "PRODUCTS", "Café", "4.00", "0.80");
        excluded.vatExemptSessionId = UUID.randomUUID();
        var excludedLegacy = sale(customer, purchasedAt, "SUBSCRIPTION", "Forfait", "12.00", null);
        excludedLegacy.vatExemptSessionId = excluded.vatExemptSessionId;
        var zeroRate = sale(customer, purchasedAt, "PRODUCTS", "Thé", "4.00", "0.00");
        var session = new CafeSessionJpaEntity();
        session.customerId = customer;
        session.calculatedPrice = new BigDecimal("4.50");
        session.endedAt = purchasedAt;
        session.vatExempt = true;

        assertThat(query.activity(List.of(excluded, excludedLegacy, zeroRate), List.of(session)).toList())
                .extracting(VatActivityView::label, VatActivityView::vatAmount)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Thé", new BigDecimal("0.00")));
    }

    private SaleJpaEntity sale(UUID customer, LocalDateTime date, String type, String label, String price, String vat) {
        var sale = new SaleJpaEntity();
        sale.customerId = customer;
        sale.type = type;
        sale.soldAt = date;
        var line = new SaleLineJpaEntity();
        line.label = label;
        line.totalPrice = new BigDecimal(price);
        line.vatAmount = vat == null ? null : new BigDecimal(vat);
        sale.lines.add(line);
        return sale;
    }

}
