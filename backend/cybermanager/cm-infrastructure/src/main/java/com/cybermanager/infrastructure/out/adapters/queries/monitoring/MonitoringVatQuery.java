package com.cybermanager.infrastructure.out.adapters.queries.monitoring;

import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.shared.VatRate;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.catalog.ProductJpaRepository;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.subscription.SubscriptionOfferJpaRepository;
import com.cybermanager.infrastructure.out.entities.catalog.ProductJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import com.cybermanager.infrastructure.out.entities.sales.SaleLineJpaEntity;
import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
class MonitoringVatQuery {

    private static final Pattern TIME_LABEL = Pattern.compile("(?:Connection time|Temps de connexion) (\\d{1,9}) min");

    private final ProductJpaRepository productRepository;
    private final SubscriptionOfferJpaRepository offerRepository;
    private final ConnectionPricingRepository pricingRepository;

    MonitoringVatQuery(ProductJpaRepository productRepository, SubscriptionOfferJpaRepository offerRepository,
                       ConnectionPricingRepository pricingRepository) {
        this.productRepository = productRepository;
        this.offerRepository = offerRepository;
        this.pricingRepository = pricingRepository;
    }

    Stream<VatActivityView> activity(List<SaleJpaEntity> sales, List<CafeSessionJpaEntity> sessions) {
        return activity(sales, sessions, false);
    }

    Stream<VatActivityView> activity(List<SaleJpaEntity> sales, List<CafeSessionJpaEntity> sessions, boolean includeCategories) {
        var taxableSales = sales.stream().filter(sale -> sale.vatExemptSessionId == null).toList();
        var taxableSessions = sessions.stream().filter(session -> !session.vatExempt).toList();
        var productLabels = includeCategories
                ? taxableSales.stream().filter(sale -> SaleType.PRODUCTS.name().equals(sale.type))
                        .flatMap(sale -> sale.lines.stream()).map(line -> line.label).filter(Objects::nonNull).collect(Collectors.toSet())
                : labelsWithoutVat(taxableSales, SaleType.PRODUCTS);
        var products = productsByName(productLabels);
        var offerRates = offerRates(labelsWithoutVat(taxableSales, SaleType.SUBSCRIPTION));
        boolean needsPricing = !labelsWithoutVat(taxableSales, SaleType.CONNECTION_TIME).isEmpty()
                || taxableSessions.stream().anyMatch(session -> session.connectionVatAmount == null);
        var pricing = needsPricing ? pricingRepository.getCurrentRule() : new ConnectionPricingRule(List.of());
        var saleLines = taxableSales.stream()
                .flatMap(sale -> sale.lines.stream().map(line -> saleVat(sale, line, products, offerRates, pricing)));
        var timeCharges = taxableSessions.stream().map(session -> sessionVat(session, pricing));
        return Stream.concat(saleLines, timeCharges);
    }

    private VatActivityView saleVat(SaleJpaEntity sale, SaleLineJpaEntity line, Map<String, List<ProductJpaEntity>> products,
                                    Map<String, List<BigDecimal>> offerRates, ConnectionPricingRule pricing) {
        var matches = line.label == null ? List.<ProductJpaEntity>of() : products.getOrDefault(line.label, List.of());
        BigDecimal amount = line.vatAmount;
        if (amount == null && line.totalPrice != null && line.label != null) {
            var price = new Money(line.totalPrice);
            Money vat = switch (sale.type) {
                case "PRODUCTS" -> VatRate.appliedTo(price, unique(matches.stream()
                        .map(product -> product.categoryReference == null ? null : product.categoryReference.vatRate).toList()));
                case "SUBSCRIPTION" -> VatRate.appliedTo(price, unique(offerRates.getOrDefault(line.label, List.of())));
                case "CONNECTION_TIME" -> pricing.vatForHistoricalPurchase(price, minutesFromLabel(line.label));
                case null, default -> null;
            };
            amount = vat == null ? null : vat.amount();
        }
        String category = "PRODUCTS".equals(sale.type) ? unique(matches.stream()
                .map(product -> product.categoryReference == null ? null : product.categoryReference.name).toList()) : null;
        return new VatActivityView(sale.customerId, line.label, sale.soldAt, amount, line.vatAmount == null && amount != null,
                sale.type, category, line.quantity, line.totalPrice);
    }

    private VatActivityView sessionVat(CafeSessionJpaEntity session, ConnectionPricingRule pricing) {
        BigDecimal amount = session.connectionVatAmount;
        if (amount == null) {
            int minutes = session.consumedMinutes == null ? 0 : session.consumedMinutes;
            var vat = pricing.vatForHistoricalPurchase(new Money(session.calculatedPrice), minutes);
            amount = vat == null ? null : vat.amount();
        }
        var purchasedAt = session.paidAt == null ? session.endedAt : session.paidAt;
        return new VatActivityView(session.customerId, "Temps de connexion", purchasedAt, amount,
                session.connectionVatAmount == null && amount != null, SaleType.CONNECTION_TIME.name(), null, 1, session.calculatedPrice);
    }

    private Set<String> labelsWithoutVat(List<SaleJpaEntity> sales, SaleType type) {
        return sales.stream()
                .filter(sale -> type.name().equals(sale.type))
                .flatMap(sale -> sale.lines.stream())
                .filter(line -> line.vatAmount == null)
                .map(line -> line.label)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Map<String, List<ProductJpaEntity>> productsByName(Set<String> names) {
        return names.isEmpty() ? Map.of() : productRepository.findByNameIn(names).stream()
                .collect(Collectors.groupingBy(product -> product.name));
    }

    private Map<String, List<BigDecimal>> offerRates(Set<String> names) {
        return names.isEmpty() ? Map.of() : offerRepository.findByNameIn(names).stream()
                .collect(Collectors.groupingBy(offer -> offer.name, Collectors.mapping(offer -> offer.vatRate, Collectors.toList())));
    }

    private <T> T unique(List<T> values) {
        var distinct = values.stream().distinct().toList();
        return distinct.size() == 1 ? distinct.getFirst() : null;
    }

    private int minutesFromLabel(String label) {
        var match = TIME_LABEL.matcher(label);
        return match.matches() ? Integer.parseInt(match.group(1)) : 0;
    }

}
