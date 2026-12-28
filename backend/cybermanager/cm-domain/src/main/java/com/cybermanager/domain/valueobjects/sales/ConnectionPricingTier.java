package com.cybermanager.domain.valueobjects.sales;

import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.shared.VatRate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

public record ConnectionPricingTier(Long id, int durationMinutes, Money price, LocalDateTime createdAt, LocalDateTime updatedAt, BigDecimal vatRate) {

    public ConnectionPricingTier(int durationMinutes, Money price) {
        this(durationMinutes, price, null);
    }

    public ConnectionPricingTier(int durationMinutes, Money price, BigDecimal vatRate) {
        this(null, durationMinutes, price, null, null, vatRate);
    }

    public ConnectionPricingTier {
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("Duration minutes must be positive");
        }
        Objects.requireNonNull(price, "price is required");
        vatRate = VatRate.normalize(vatRate);
    }

}
