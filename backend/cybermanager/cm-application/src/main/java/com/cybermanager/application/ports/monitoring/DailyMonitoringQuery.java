package com.cybermanager.application.ports.monitoring;

import com.cybermanager.application.views.monitoring.DailyCustomerActivityView;
import com.cybermanager.application.views.monitoring.DailyCustomerView;
import com.cybermanager.application.views.monitoring.VatActivityView;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface DailyMonitoringQuery {

    List<DailyCustomerView> getDailyCustomers(LocalDateTime start, LocalDateTime endExclusive, boolean includeCollections);

    DailyCustomerActivityView getDailyCustomerActivity(UUID customerId, LocalDateTime start, LocalDateTime endExclusive);

    List<VatActivityView> getVatActivity(LocalDateTime start, LocalDateTime endExclusive);

    List<VatActivityView> getVatReportActivity(LocalDateTime start, LocalDateTime endExclusive);

}
