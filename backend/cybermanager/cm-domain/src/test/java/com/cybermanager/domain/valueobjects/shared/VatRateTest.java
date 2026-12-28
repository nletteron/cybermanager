package com.cybermanager.domain.valueobjects.shared;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VatRateTest {

    @Test
    void shouldApplyAndRoundTheRateOnThePurchaseAmount() {
        assertEquals(Money.of("2.40"), VatRate.appliedTo(Money.of("12"), new BigDecimal("20")));
        assertEquals(Money.of("0.25"), VatRate.appliedTo(Money.of("4.50"), new BigDecimal("5.50")));
        assertEquals(Money.of("0.00"), VatRate.appliedTo(Money.of("1"), BigDecimal.ZERO));
        assertNull(VatRate.appliedTo(Money.of("1"), null));
    }

    @Test
    void shouldValidateTheRateAndKeepHundredths() {
        assertEquals(new BigDecimal("5.50"), VatRate.normalize(new BigDecimal("5.500")));
        assertThrows(IllegalArgumentException.class, () -> VatRate.normalize(new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class, () -> VatRate.normalize(new BigDecimal("100.01")));
        assertThrows(IllegalArgumentException.class, () -> VatRate.normalize(new BigDecimal("5.555")));
    }

}
