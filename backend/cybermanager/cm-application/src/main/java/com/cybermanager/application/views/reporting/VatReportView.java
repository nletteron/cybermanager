package com.cybermanager.application.views.reporting;

import java.math.BigDecimal;
import java.util.List;

public record VatReportView(
        List<VatReportRow> rows, List<String> categories, BigDecimal purchaseTotal, BigDecimal vatTotal, long missingVatCount
) {

}
