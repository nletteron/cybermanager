package com.cybermanager.api.dtos.reporting;

import java.math.BigDecimal;
import java.util.List;

public record VatReportResponse(
        List<VatReportRowResponse> rows, List<String> categories, BigDecimal purchaseTotal, BigDecimal vatTotal, long missingVatCount
) {

}
