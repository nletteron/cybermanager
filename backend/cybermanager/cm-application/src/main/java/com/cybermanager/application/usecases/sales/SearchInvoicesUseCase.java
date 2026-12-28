package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.views.sales.InvoiceSummaryView;
import com.cybermanager.domain.businessobjects.sales.Invoice;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.queries.sales.SearchInvoicesQuery;
import com.cybermanager.domain.valueobjects.sales.InvoiceStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class SearchInvoicesUseCase {

    private final InvoiceRepository invoiceRepository;

    public SearchInvoicesUseCase(
            InvoiceRepository invoiceRepository
    ) {
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true)
    public List<InvoiceSummaryView> execute(SearchInvoicesQuery query) {
        InvoiceStatus status = query.status() == null || query.status().isBlank() ? null : InvoiceStatus.valueOf(query.status().toUpperCase());
        return invoiceRepository.search(query.invoiceNumber(), query.customerName(), status, query.startDate(), query.endDate()).stream()
                .map(this::toSummaryView)
                .toList();
    }

    private InvoiceSummaryView toSummaryView(Invoice invoice) {
        return new InvoiceSummaryView(
                invoice.id(),
                invoice.saleId(),
                invoice.invoiceNumber(),
                invoice.customerName(),
                invoice.issuedAt(),
                invoice.status().name(),
                invoice.totalAmount().amount()
        );
    }

}
