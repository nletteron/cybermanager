package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.sales.InvoicePdfRenderer;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.sales.InvoicePdfView;
import com.cybermanager.domain.businessobjects.sales.Invoice;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.queries.sales.ReissueInvoicePdfQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReissueInvoicePdfUseCase {

    private final InvoiceRepository invoiceRepository;
    private final InvoicePdfRenderer invoicePdfRenderer;

    public ReissueInvoicePdfUseCase(
            InvoiceRepository invoiceRepository,
            InvoicePdfRenderer invoicePdfRenderer
    ) {
        this.invoiceRepository = invoiceRepository;
        this.invoicePdfRenderer = invoicePdfRenderer;
    }

    @Transactional(readOnly = true)
    public InvoicePdfView execute(ReissueInvoicePdfQuery query) {
        Invoice invoice = invoiceRepository.findById(query.invoiceId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.INVOICE_NOT_FOUND, "Invoice not found"));
        return toPdfView(invoice);
    }

    private InvoicePdfView toPdfView(Invoice invoice) {
        return new InvoicePdfView(
                invoice.id(),
                invoice.invoiceNumber(),
                invoice.invoiceNumber() + ".pdf",
                "application/pdf",
                invoicePdfRenderer.render(invoice)
        );
    }

}
