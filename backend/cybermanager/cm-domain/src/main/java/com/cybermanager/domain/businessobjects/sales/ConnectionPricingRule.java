package com.cybermanager.domain.businessobjects.sales;

import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.shared.VatRate;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

public record ConnectionPricingRule(List<ConnectionPricingTier> tiers) {

    public ConnectionPricingRule {
        Objects.requireNonNull(tiers, "tiers are required");
        var sortedTiers = tiers.stream()
                .sorted(Comparator.comparingInt(ConnectionPricingTier::durationMinutes))
                .toList();
        for (int index = 1; index < sortedTiers.size(); index++) {
            if (sortedTiers.get(index).durationMinutes() == sortedTiers.get(index - 1).durationMinutes()) {
                throw new IllegalArgumentException("Pricing tier durations must be unique");
            }
        }
        tiers = List.copyOf(sortedTiers);
    }

    public Money priceForMinutes(int minutes) {
        return quoteForMinutes(minutes).grossPrice();
    }

    public ConnectionPrice quoteForMinutes(int minutes) {
        if (minutes <= 0) {
            throw new IllegalArgumentException("Minutes must be positive");
        }
        if (tiers.isEmpty()) {
            throw new IllegalStateException("Connection pricing grid is not configured");
        }

        var prices = new BigDecimal[minutes + 1];
        var selectedTiers = new ConnectionPricingTier[minutes + 1];
        var tierCounts = new int[minutes + 1];
        prices[0] = BigDecimal.ZERO;

        for (int coveredMinutes = 1; coveredMinutes <= minutes; coveredMinutes++) {
            for (ConnectionPricingTier tier : tiers) {
                int previousMinutes = Math.max(0, coveredMinutes - tier.durationMinutes());
                BigDecimal candidate = prices[previousMinutes].add(tier.price().amount());
                int candidateTierCount = tierCounts[previousMinutes] + 1;
                int comparison = prices[coveredMinutes] == null ? -1 : candidate.compareTo(prices[coveredMinutes]);
                if (comparison < 0 || (comparison == 0 && candidateTierCount < tierCounts[coveredMinutes])) {
                    prices[coveredMinutes] = candidate;
                    selectedTiers[coveredMinutes] = tier;
                    tierCounts[coveredMinutes] = candidateTierCount;
                }
            }
        }

        return new ConnectionPrice(new Money(prices[minutes]), vatForCover(minutes, selectedTiers));
    }

    public Money vatForHistoricalPurchase(Money purchaseAmount, int minutes) {
        var rates = tiers.stream().map(ConnectionPricingTier::vatRate).distinct().toList();
        Money vat = null;
        if (rates.size() == 1) {
            vat = VatRate.appliedTo(purchaseAmount, rates.getFirst());
        } else if (!tiers.isEmpty() && minutes > 0) {
            var quote = quoteForMinutes(minutes);
            if (purchaseAmount.equals(quote.grossPrice())) {
                vat = quote.vatAmount();
            }
        }
        return vat;
    }

    private Money vatForCover(int minutes, ConnectionPricingTier[] selectedTiers) {
        var grossByRate = new HashMap<BigDecimal, Money>();
        boolean missingRate = false;
        int remaining = minutes;
        while (remaining > 0) {
            ConnectionPricingTier tier = selectedTiers[remaining];
            if (tier.vatRate() == null) {
                missingRate = true;
            } else {
                grossByRate.merge(tier.vatRate(), tier.price(), Money::add);
            }
            remaining -= tier.durationMinutes();
        }
        Money vat = missingRate ? null : grossByRate.entrySet().stream()
                .map(entry -> VatRate.appliedTo(entry.getValue(), entry.getKey()))
                .reduce(Money.of("0"), Money::add);
        return vat;
    }

}

