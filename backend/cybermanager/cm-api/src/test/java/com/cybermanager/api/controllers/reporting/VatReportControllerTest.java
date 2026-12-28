package com.cybermanager.api.controllers.reporting;

import com.cybermanager.application.usecases.reporting.ExportVatReportUseCase;
import com.cybermanager.application.usecases.reporting.SearchVatReportUseCase;
import com.cybermanager.application.views.reporting.VatReportFileView;
import com.cybermanager.application.views.reporting.VatReportView;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.infrastructure.out.adapters.security.users.AuthenticatedActor;
import com.cybermanager.infrastructure.out.adapters.security.users.JwtAccessTokenReader;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VatReportControllerTest {

    @Test
    void shouldBindTheSameQueryForTheReportAndThePdf() throws Exception {
        var search = mock(SearchVatReportUseCase.class);
        var export = mock(ExportVatReportUseCase.class);
        var tokenReader = mock(JwtAccessTokenReader.class);
        var mvc = MockMvcBuilders.standaloneSetup(new VatReportController(search, export, tokenReader)).build();
        var query = new VatReportQuery(null, LocalDate.of(2026, 8, 12), SaleType.PRODUCTS, "Café", "Boissons", "");
        var bytes = new byte[] {1, 2, 3};
        when(tokenReader.read("valid")).thenReturn(new AuthenticatedActor("operator@example.test", Set.of("EMPLOYEE")));
        when(search.execute(query)).thenReturn(new VatReportView(List.of(), List.of("Boissons"),
                BigDecimal.ZERO, BigDecimal.ZERO, 0));
        when(export.execute(query)).thenReturn(new VatReportFileView("rapport-tva.pdf", bytes));

        mvc.perform(get("/api/vat").param("endDate", "2026-08-12").param("type", "PRODUCTS")
                        .param("item", "Café").param("category", "Boissons").header(HttpHeaders.AUTHORIZATION, "Bearer valid"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/vat/pdf").param("endDate", "2026-08-12").param("type", "PRODUCTS")
                        .param("item", "Café").param("category", "Boissons").header(HttpHeaders.AUTHORIZATION, "Bearer valid"))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"rapport-tva.pdf\""))
                .andExpect(content().bytes(bytes));

        verify(search).execute(query);
        verify(export).execute(query);
    }

}
