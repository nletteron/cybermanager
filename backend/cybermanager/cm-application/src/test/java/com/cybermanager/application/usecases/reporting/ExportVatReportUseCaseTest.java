package com.cybermanager.application.usecases.reporting;

import com.cybermanager.application.services.reporting.VatReportPdfRenderer;
import com.cybermanager.application.views.reporting.VatReportView;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExportVatReportUseCaseTest {

    @Test
    void shouldExportTheSameFilteredReportAsTheScreen() {
        var search = mock(SearchVatReportUseCase.class);
        var renderer = mock(VatReportPdfRenderer.class);
        var query = new VatReportQuery(null, null, SaleType.SUBSCRIPTION, "Forfait", "", "");
        var report = new VatReportView(List.of(), List.of(), BigDecimal.ZERO, BigDecimal.ZERO, 0);
        var pdf = new byte[] {1, 2, 3};
        when(search.execute(query)).thenReturn(report);
        when(renderer.render(query, report)).thenReturn(pdf);

        var result = new ExportVatReportUseCase(search, renderer).execute(query);

        assertEquals("rapport-tva.pdf", result.fileName());
        assertArrayEquals(pdf, result.content());
    }

}
