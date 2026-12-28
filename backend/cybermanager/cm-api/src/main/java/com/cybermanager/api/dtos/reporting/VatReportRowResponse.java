package com.cybermanager.api.dtos.reporting;

import java.math.BigDecimal;

public record VatReportRowResponse(
        String purchaseDate, String customerName, String label, String type, String category, int quantity,
        BigDecimal purchaseAmount, BigDecimal vatAmount, boolean reconstructed
) {

}
