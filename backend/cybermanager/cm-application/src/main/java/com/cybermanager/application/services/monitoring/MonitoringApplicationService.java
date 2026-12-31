package com.cybermanager.application.services.monitoring;

import com.cybermanager.application.ports.monitoring.DailyMonitoringQuery;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.monitoring.DailyCustomerActivityView;
import com.cybermanager.application.views.monitoring.DailyCustomerView;
import com.cybermanager.application.views.monitoring.VatActivityView;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class MonitoringApplicationService {

    private final DailyMonitoringQuery queryAdapter;

    public MonitoringApplicationService(DailyMonitoringQuery queryAdapter) {
        this.queryAdapter = queryAdapter;
    }

    public List<DailyCustomerView> customers(LocalDate startDate, LocalDate endDate, boolean includeCollections) {
        LocalDate start = resolveStartDate(startDate, endDate);
        LocalDate end = resolveEndDate(start, endDate);
        return queryAdapter.getDailyCustomers(start.atStartOfDay(), end.plusDays(1).atStartOfDay(), includeCollections);
    }

    public DailyCustomerActivityView customerActivity(UUID customerId, LocalDate startDate, LocalDate endDate) {
        LocalDate start = resolveStartDate(startDate, endDate);
        LocalDate end = resolveEndDate(start, endDate);
        return queryAdapter.getDailyCustomerActivity(customerId, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    public List<VatActivityView> vatActivity(LocalDate startDate, LocalDate endDate) {
        LocalDate start = resolveStartDate(startDate, endDate);
        LocalDate end = resolveEndDate(start, endDate);
        return queryAdapter.getVatActivity(start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    private LocalDate resolveStartDate(LocalDate startDate, LocalDate endDate) {
        LocalDate start = startDate;
        if (start == null) {
            start = endDate == null ? LocalDate.now() : endDate;
        }
        return start;
    }

    private LocalDate resolveEndDate(LocalDate start, LocalDate endDate) {
        LocalDate end = endDate == null ? start : endDate;
        if (end.isBefore(start) || end.equals(LocalDate.MAX)) {
            throw new BusinessException(
                    BusinessErrorType.VALIDATION,
                    BusinessErrorCode.MONITORING_PERIOD_INVALID,
                    "La date de fin doit être valide et égale ou postérieure à la date de début."
            );
        }
        return end;
    }

}

