package com.cybermanager.domain.queries.reporting;

import com.cybermanager.domain.valueobjects.sales.SaleType;

import java.time.LocalDate;

public record VatReportQuery(
        LocalDate startDate, LocalDate endDate, SaleType type, String item, String category, String customer
) {

    public VatReportQuery {
        item = item == null ? "" : item.strip();
        category = category == null ? "" : category.strip();
        customer = customer == null ? "" : customer.strip();
    }

}
