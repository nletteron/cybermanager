package com.cybermanager.application.views.reporting;

import com.cybermanager.application.views.monitoring.VatActivityView;

public record VatReportRow(VatActivityView purchase, String customerName) {

}
