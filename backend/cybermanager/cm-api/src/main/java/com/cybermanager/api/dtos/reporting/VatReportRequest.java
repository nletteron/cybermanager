package com.cybermanager.api.dtos.reporting;

import com.cybermanager.domain.valueobjects.sales.SaleType;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record VatReportRequest(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
        SaleType type, String item, String category, String customer
) {

}
