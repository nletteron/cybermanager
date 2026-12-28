package com.cybermanager.application.usecases.reporting;

import com.cybermanager.application.services.reporting.VatReportPdfRenderer;
import com.cybermanager.application.views.reporting.VatReportFileView;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import org.springframework.stereotype.Service;

@Service
public class ExportVatReportUseCase {

    private final SearchVatReportUseCase searchVatReport;
    private final VatReportPdfRenderer renderer;

    public ExportVatReportUseCase(SearchVatReportUseCase searchVatReport, VatReportPdfRenderer renderer) {
        this.searchVatReport = searchVatReport;
        this.renderer = renderer;
    }

    public VatReportFileView execute(VatReportQuery query) {
        return new VatReportFileView("rapport-tva.pdf", renderer.render(query, searchVatReport.execute(query)));
    }

}
