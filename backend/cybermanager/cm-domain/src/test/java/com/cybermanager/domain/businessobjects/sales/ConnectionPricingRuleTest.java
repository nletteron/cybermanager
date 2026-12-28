package com.cybermanager.domain.businessobjects.sales;

import com.cybermanager.domain.ContractTestSupport;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConnectionPricingRuleTest {

    @Test
    void shouldExposeDeclaredContract() {
        ContractTestSupport.assertRecordContract(ConnectionPricingRule.class);
    }

    @Test
    void shouldAddTheVatFromTheTiersActuallyUsedToCoverTheTime() {
        var pricing = new ConnectionPricingRule(List.of(
                new ConnectionPricingTier(30, Money.of("6.00"), new BigDecimal("20")),
                new ConnectionPricingTier(60, Money.of("8.80"), new BigDecimal("10"))
        ));

        var quote = pricing.quoteForMinutes(90);

        assertEquals(Money.of("14.80"), quote.grossPrice());
        assertEquals(Money.of("2.08"), quote.vatAmount());
    }

    @Test
    void shouldKeepLegacyVatUnknownInsteadOfAssumingAZeroRate() {
        var pricing = new ConnectionPricingRule(List.of(new ConnectionPricingTier(30, Money.of("6.00"))));

        assertNull(pricing.quoteForMinutes(30).vatAmount());
    }

    @Test
    void shouldRoundOncePerRateWhenATierIsUsedSeveralTimes() {
        var pricing = new ConnectionPricingRule(List.of(
                new ConnectionPricingTier(30, Money.of("1.00"), new BigDecimal("20.00"))
        ));

        assertEquals(Money.of("0.60"), pricing.quoteForMinutes(90).vatAmount());
    }

    @Test
    void shouldApplyTheUniformRateToTheOriginalSessionPrice() {
        var pricing = new ConnectionPricingRule(List.of(
                new ConnectionPricingTier(30, Money.of("2.00"), new BigDecimal("5.50")),
                new ConnectionPricingTier(60, Money.of("3.00"), new BigDecimal("5.50"))
        ));

        assertEquals(Money.of("0.25"), pricing.vatForHistoricalPurchase(Money.of("4.50"), 83));
    }

}
