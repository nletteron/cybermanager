package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.sales.InvoiceDetailView;
import com.cybermanager.application.views.sales.InvoiceLineView;
import com.cybermanager.domain.businessobjects.sales.Invoice;
import com.cybermanager.domain.commands.sales.CancelInvoiceCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.valueobjects.sales.InvoiceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CancelInvoiceUseCase {

    private final InvoiceRepository invoiceRepository;

    public CancelInvoiceUseCase(
            InvoiceRepository invoiceRepository
    ) {
        this.invoiceRepository = invoiceRepository;
    }

    public InvoiceDetailView execute(CancelInvoiceCommand command) {
        Invoice invoice = invoiceRepository.findById(command.invoiceId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.INVOICE_NOT_FOUND, "Invoice not found"));
        if (invoice.status() == InvoiceStatus.CANCELLED) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.INVOICE_ALREADY_CANCELLED, "Invoice is already cancelled");
        }
        Invoice cancelled = invoiceRepository.save(new Invoice(
                invoice.id(),
                invoice.saleId(),
                invoice.invoiceNumber(),
                invoice.customerId(),
                invoice.customerName(),
                invoice.issuedAt(),
                InvoiceStatus.CANCELLED,
                invoice.totalAmount(),
                invoice.lines()
        ));
        return toDetailView(cancelled);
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
