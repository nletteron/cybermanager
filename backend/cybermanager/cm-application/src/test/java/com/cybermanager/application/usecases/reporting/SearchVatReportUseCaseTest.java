package com.cybermanager.application.usecases.reporting;

import com.cybermanager.application.ports.monitoring.DailyMonitoringQuery;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.CustomerStatus;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SearchVatReportUseCaseTest {

    @Test
    void shouldApplyAllFiltersBeforeCalculatingTotalsAndKeepUnrecordedVatVisible() {
        var monitoring = mock(DailyMonitoringQuery.class);
        var customers = mock(CustomerRepository.class);
        var useCase = new SearchVatReportUseCase(monitoring, customers);
        var start = LocalDate.of(2026, 8, 12);
        var end = start.plusDays(2);
        var alice = CustomerId.newId();
        var bob = CustomerId.newId();
        when(monitoring.getVatReportActivity(start.atStartOfDay(), end.plusDays(1).atStartOfDay())).thenReturn(List.of(
                purchase(alice.value(), start, "Café double", "Boissons", SaleType.PRODUCTS, "1.20"),
                purchase(alice.value(), end, "Café simple", "Boissons", SaleType.PRODUCTS, null),
                purchase(alice.value(), start, "Café abonnement", null, SaleType.SUBSCRIPTION, "3.00"),
                purchase(alice.value(), start, "Café gâteau", "Snacks", SaleType.PRODUCTS, "2.00"),
                purchase(bob.value(), start, "Café double", "Boissons", SaleType.PRODUCTS, "0.80")
        ));
        when(customers.findByIds(List.of(alice, bob))).thenReturn(List.of(
                new Customer(alice, "Élise", CustomerType.WALK_IN, CustomerStatus.ACTIVE, 0),
                new Customer(bob, "Bob", CustomerType.WALK_IN, CustomerStatus.ACTIVE, 0)
        ));

        var report = useCase.execute(new VatReportQuery(start, end, SaleType.PRODUCTS, "cafe", "Boissons", "elise"));

        assertEquals(2, report.rows().size());
        assertEquals(new BigDecimal("24.00"), report.purchaseTotal());
        assertEquals(new BigDecimal("1.20"), report.vatTotal());
        assertEquals(1, report.missingVatCount());
        assertEquals(List.of("Boissons", "Snacks"), report.categories());
    }

    @Test
    void shouldLoadAllDatesWhenNoneAreSelectedAndRejectAnInvertedPeriod() {
        var monitoring = mock(DailyMonitoringQuery.class);
        var customers = mock(CustomerRepository.class);
        var useCase = new SearchVatReportUseCase(monitoring, customers);
        var date = LocalDate.of(2026, 8, 12);

        assertThrows(BusinessException.class,
                () -> useCase.execute(new VatReportQuery(date, date.minusDays(1), null, null, null, null)));
        verifyNoInteractions(monitoring, customers);

        useCase.execute(new VatReportQuery(null, null, null, null, null, null));
        verify(monitoring).getVatReportActivity(LocalDate.of(1, 1, 1).atStartOfDay(), LocalDate.of(10000, 1, 1).atStartOfDay());
    }

    private VatActivityView purchase(UUID customer, LocalDate date, String label, String category, SaleType type, String vat) {
        return new VatActivityView(customer, label, date.atTime(12, 0), vat == null ? null : new BigDecimal(vat),
                false, type.name(), category, 1, new BigDecimal("12.00"));
    }

}
