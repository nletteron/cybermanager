package com.cybermanager.application.usecases.session;

import com.cybermanager.application.ApplicationClassContractAssertions;
import com.cybermanager.application.services.sales.InvoiceNumberGenerator;
import com.cybermanager.application.services.sales.InvoicePdfRenderer;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.PaySessionAndCreateInvoiceCommand;
import com.cybermanager.domain.ports.company.CompanyProfileRepository;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.InvoiceRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class PaySessionAndCreateInvoiceUseCaseTest {

    @Test
    void shouldExposeSingleExecuteMethod() {
        ApplicationClassContractAssertions.assertSinglePublicExecuteMethod(PaySessionAndCreateInvoiceUseCase.class);
    }

    @Test
    void shouldInvoiceOnlyTheAdjustedBillableMinutes() {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var pricing = mock(ConnectionPricingRepository.class);
        var invoices = mock(InvoiceRepository.class);
        var renderer = mock(InvoicePdfRenderer.class);
        var customer = Customer.createWalkIn("Client");
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var adjusted = CafeSession.start(customer.id(), "PC", start)
                .stop(start.plusHours(1), new ConnectionPrice(Money.of("60"), Money.of("12")), 0)
                .adjustTime(420, 2);
        when(sessions.findByIdForUpdate(adjusted.id())).thenReturn(Optional.of(adjusted));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(pricing.getCurrentRule()).thenReturn(new ConnectionPricingRule(List.of(new ConnectionPricingTier(1, Money.of("1")))));
        when(invoices.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(renderer.render(any())).thenReturn(new byte[0]);
        var useCase = new PaySessionAndCreateInvoiceUseCase(sessions, customers, pricing, mock(DebtRepository.class),
                mock(SaleRepository.class), mock(SubscriptionOfferRepository.class), invoices, renderer, new InvoiceNumberGenerator());

        useCase.execute(new PaySessionAndCreateInvoiceCommand(adjusted.id().value(), new BigDecimal("5.00"), List.of(), false, false));

        verify(sessions).save(argThat(paid -> paid.paid() && paid.consumedSeconds() == 420 && paid.calculatedPrice().equals(Money.of("5"))));
        verify(invoices).save(argThat(invoice -> invoice.totalAmount().equals(Money.of("5"))));
    }

    @Test
    void shouldIssueAnInvoiceForTheSameAmountAndExcludeThePurchaseFromVat() throws IOException {
        var sessions = mock(CafeSessionRepository.class);
        var customers = mock(CustomerRepository.class);
        var sales = mock(SaleRepository.class);
        var invoices = mock(InvoiceRepository.class);
        var customer = Customer.createWalkIn("Jean");
        var start = LocalDateTime.of(2026, 12, 30, 10, 0);
        var session = CafeSession.start(customer.id(), "SESSION", start)
                .stop(start.plusHours(1), new ConnectionPrice(Money.of("10"), Money.of("2")));
        var line = SaleLine.withVatRate("Café", 1, Money.of("3"), Money.of("3"), new BigDecimal("20"));
        var sale = Sale.create(customer.id(), session.id().value(), SaleType.PRODUCTS, start.plusMinutes(5), List.of(line), line.totalPrice());
        when(sessions.findByIdForUpdate(session.id())).thenReturn(Optional.of(session));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(customer.id())).thenReturn(Optional.of(customer));
        when(sales.findByCustomerId(customer.id())).thenReturn(List.of(sale));
        when(invoices.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new PaySessionAndCreateInvoiceUseCase(sessions, customers, mock(ConnectionPricingRepository.class),
                mock(DebtRepository.class), sales, mock(SubscriptionOfferRepository.class), invoices,
                new InvoicePdfRenderer(mock(CompanyProfileRepository.class)), new InvoiceNumberGenerator());

        var invoice = useCase.execute(new PaySessionAndCreateInvoiceCommand(
                session.id().value(), new BigDecimal("13.00"), List.of(), false, true));

        verify(sales).excludeFromVat(List.of(sale.id()), session.id());
        verify(sessions).save(argThat(paid -> paid.vatExempt() && paid.paid()));
        verify(invoices).save(argThat(saved -> saved.totalAmount().equals(Money.of("13.00")) && saved.lines().size() == 2));
        try (var pdf = Loader.loadPDF(invoice.content())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Café"));
            assertFalse(text.contains("TVA"));
        }
    }

}
