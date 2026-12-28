package com.cybermanager.api.controllers.reporting;

import com.cybermanager.api.abstracts.ApiSupport;
import com.cybermanager.api.dtos.reporting.VatReportRequest;
import com.cybermanager.api.dtos.reporting.VatReportResponse;
import com.cybermanager.api.dtos.reporting.VatReportRowResponse;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.usecases.reporting.ExportVatReportUseCase;
import com.cybermanager.application.usecases.reporting.SearchVatReportUseCase;
import com.cybermanager.application.views.reporting.VatReportRow;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.infrastructure.out.adapters.security.users.JwtAccessTokenReader;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vat")
public class VatReportController {

    private final SearchVatReportUseCase searchVatReport;
    private final ExportVatReportUseCase exportVatReport;
    private final JwtAccessTokenReader tokenReader;

    public VatReportController(SearchVatReportUseCase searchVatReport, ExportVatReportUseCase exportVatReport,
                               JwtAccessTokenReader tokenReader) {
        this.searchVatReport = searchVatReport;
        this.exportVatReport = exportVatReport;
        this.tokenReader = tokenReader;
    }

    @GetMapping
    public VatReportResponse search(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @ModelAttribute VatReportRequest request
    ) {
        ApiSupport.actor(authorization, tokenReader);
        var report = searchVatReport.execute(toQuery(request));
        return new VatReportResponse(report.rows().stream().map(this::toResponse).toList(), report.categories(),
                report.purchaseTotal(), report.vatTotal(), report.missingVatCount());
    }

    @GetMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> export(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @ModelAttribute VatReportRequest request
    ) {
        ApiSupport.actor(authorization, tokenReader);
        var file = exportVatReport.execute(toQuery(request));
        var disposition = ContentDisposition.attachment().filename(file.fileName()).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(file.content());
    }

    private VatReportQuery toQuery(VatReportRequest request) {
        return new VatReportQuery(request.startDate(), request.endDate(), request.type(), request.item(),
                request.category(), request.customer());
    }

    private VatReportRowResponse toResponse(VatReportRow row) {
        var purchase = row.purchase();
        return new VatReportRowResponse(DateTimeLabelFormatter.format(purchase.purchasedAt()), row.customerName(),
                purchase.label(), purchase.purchaseType(), purchase.category(), purchase.quantity(), purchase.purchaseAmount(),
                purchase.vatAmount(), purchase.reconstructed());
    }

}
