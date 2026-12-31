package com.cybermanager.application.services.monitoring;

import com.cybermanager.application.ports.monitoring.DailyMonitoringQuery;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.monitoring.DailyCustomerActivityView;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MonitoringApplicationServiceTest {

    @Test
    void shouldDelegateDailyCustomersLookup() {
        DailyMonitoringQuery queryAdapter = mock(DailyMonitoringQuery.class);
        MonitoringApplicationService service = new MonitoringApplicationService(queryAdapter);

        LocalDate today = LocalDate.now();

        service.customers(null, null, false);

        verify(queryAdapter).getDailyCustomers(today.atStartOfDay(), today.plusDays(1).atStartOfDay(), false);
    }

    @Test
    void shouldDelegateCustomerActivityLookup() {
        DailyMonitoringQuery queryAdapter = mock(DailyMonitoringQuery.class);
        MonitoringApplicationService service = new MonitoringApplicationService(queryAdapter);
        UUID customerId = UUID.randomUUID();
        DailyCustomerActivityView activity = mock(DailyCustomerActivityView.class);

        LocalDate start = LocalDate.of(2026, 8, 12);
        LocalDate end = start.plusDays(2);

        when(queryAdapter.getDailyCustomerActivity(customerId, start.atStartOfDay(), end.plusDays(1).atStartOfDay()))
                .thenReturn(activity);

        assertSame(activity, service.customerActivity(customerId, start, end));
    }

    @Test
    void shouldUseADayWhenOnlyOneDateIsProvided() {
        DailyMonitoringQuery queryAdapter = mock(DailyMonitoringQuery.class);
        MonitoringApplicationService service = new MonitoringApplicationService(queryAdapter);
        LocalDate date = LocalDate.of(2026, 8, 12);

        service.customers(null, date, true);

        verify(queryAdapter).getDailyCustomers(date.atStartOfDay(), date.plusDays(1).atStartOfDay(), true);
    }

    @Test
    void shouldRejectAnInvertedPeriod() {
        DailyMonitoringQuery queryAdapter = mock(DailyMonitoringQuery.class);
        MonitoringApplicationService service = new MonitoringApplicationService(queryAdapter);
        LocalDate start = LocalDate.of(2026, 8, 12);

        var exception = assertThrows(BusinessException.class, () -> service.customers(start, start.minusDays(1), false));

        assertEquals(BusinessErrorCode.MONITORING_PERIOD_INVALID, exception.businessErrorCode());
        verifyNoInteractions(queryAdapter);
    }

}
