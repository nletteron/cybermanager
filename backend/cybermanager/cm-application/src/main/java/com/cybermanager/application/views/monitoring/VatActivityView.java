package com.cybermanager.application.views.monitoring;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record VatActivityView(
        UUID customerId, String label, LocalDateTime purchasedAt, BigDecimal vatAmount, boolean reconstructed,
        String purchaseType, String category, int quantity, BigDecimal purchaseAmount
) {

}
