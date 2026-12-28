package com.cybermanager.api.dtos.monitoring;

import java.math.BigDecimal;
import java.util.UUID;

public record VatActivityResponse(UUID customerId, String label, String purchasedAt, BigDecimal vatAmount, boolean reconstructed) {

}
