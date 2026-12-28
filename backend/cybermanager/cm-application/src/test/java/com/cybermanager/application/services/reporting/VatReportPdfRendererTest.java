package com.cybermanager.application.services.reporting;

import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.application.views.reporting.VatReportRow;
import com.cybermanager.application.views.reporting.VatReportView;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class VatReportPdfRendererTest {

    @Test
    void shouldRenderEveryPurchaseAcrossPagesWithFiltersAndTotals() throws Exception {
        var date = LocalDate.of(2026, 8, 12);
        var customer = UUID.randomUUID();
        var rows = IntStream.rangeClosed(1, 85).mapToObj(index -> new VatReportRow(
                new VatActivityView(customer, "Café numéro " + index, date.atTime(12, 0), new BigDecimal("0.24"),
                        index == 1, SaleType.PRODUCTS.name(), "Boissons", 1, new BigDecimal("1.20")), "Élise"))
                .toList();
        var query = new VatReportQuery(date, date.plusDays(1), SaleType.PRODUCTS, "Café", "Boissons", "Élise");
        var report = new VatReportView(rows, List.of("Boissons"), new BigDecimal("102.00"), new BigDecimal("20.40"), 0);

        var file = new VatReportPdfRenderer().render(query, report);

        try (var pdf = Loader.loadPDF(file)) {
            var content = new PDFTextStripper().getText(pdf);
            assertTrue(pdf.getNumberOfPages() > 1);
            assertTrue(content.contains("12/08/2026 au 13/08/2026"));
            assertTrue(content.contains("20,40 EUR"));
            assertTrue(content.contains("Café numéro 1 × 1"));
            assertTrue(content.contains("Café numéro 85 × 1"));
            assertTrue(content.contains("Taux actuel"));
        }
    }

}
