package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.sales.InvoiceDetailView;
import com.cybermanager.application.views.sales.InvoiceLineView;
import com.cybermanager.domain.businessobjects.sales.Invoice;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.queries.sales.GetInvoiceDetailQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GetInvoiceDetailUseCase {

    private final InvoiceRepository invoiceRepository;

    public GetInvoiceDetailUseCase(
            InvoiceRepository invoiceRepository
    ) {
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true)
    public InvoiceDetailView execute(GetInvoiceDetailQuery query) {
        var invoice = invoiceRepository.findById(query.invoiceId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.INVOICE_NOT_FOUND, "Invoice not found"));
        return toDetailView(invoice);
    }

    private InvoiceDetailView toDetailView(Invoice invoice) {
        return new InvoiceDetailView(
                invoice.id(),
                invoice.saleId(),
                invoice.invoiceNumber(),
                invoice.customerId() == null ? null : invoice.customerId().value(),
                invoice.customerName(),
                invoice.issuedAt(),
                invoice.status().name(),
                invoice.totalAmount().amount(),
                invoice.lines().stream()
                        .map(line -> new InvoiceLineView(line.label(), line.quantity(), line.unitPrice().amount(), line.totalPrice().amount()))
                        .toList()
        );
    }

}
