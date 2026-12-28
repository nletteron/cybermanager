package com.cybermanager.domain.valueobjects.shared;

import java.math.BigDecimal;

public final class VatRate {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private VatRate() {
    }

    public static BigDecimal normalize(BigDecimal rate) {
        BigDecimal normalized = rate == null ? null : rate.stripTrailingZeros();
        if (normalized != null && (normalized.signum() < 0 || normalized.compareTo(HUNDRED) > 0 || normalized.scale() > 2)) {
            throw new IllegalArgumentException("La TVA doit être comprise entre 0 et 100 %, avec deux décimales au maximum.");
        }
        return normalized == null ? null : normalized.setScale(2);
    }

    public static Money appliedTo(Money purchaseAmount, BigDecimal rate) {
        Money vat = null;
        if (rate != null) {
            BigDecimal amount = purchaseAmount.amount().multiply(rate).movePointLeft(2);
            vat = new Money(amount);
        }
        return vat;
    }

}
