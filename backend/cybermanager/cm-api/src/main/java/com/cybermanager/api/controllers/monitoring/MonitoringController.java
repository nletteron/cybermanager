package com.cybermanager.api.controllers.monitoring;

import com.cybermanager.api.dtos.monitoring.CollectedSaleResponse;
import com.cybermanager.api.dtos.monitoring.DayCustomerActivityResponse;
import com.cybermanager.api.dtos.monitoring.DayCustomerResponse;
import com.cybermanager.api.dtos.monitoring.GiftActivityResponse;
import com.cybermanager.api.dtos.monitoring.SaleActivityResponse;
import com.cybermanager.api.dtos.monitoring.SessionActivityResponse;
import com.cybermanager.api.dtos.monitoring.VatActivityResponse;
import com.cybermanager.application.services.monitoring.MonitoringApplicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/day-monitoring/customers")
public class MonitoringController {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final MonitoringApplicationService service;

    public MonitoringController(MonitoringApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<DayCustomerResponse>> customers(
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "includeCollections", defaultValue = "false") boolean includeCollections
    ) {
        return ResponseEntity.ok(service.customers(startDate, endDate, includeCollections).stream()
                .map(view -> new DayCustomerResponse(
                        view.customerId(),
                        view.name(),
                        view.type(),
                        view.remainingMinutes(),
                        view.consumedMinutes(),
                        view.purchasesTotal(),
                        view.debtTotal(),
                        view.collectedTotal(),
                        view.sessionState(),
                        view.vatTotal(),
                        view.missingVatCount(),
                        view.collections().stream()
                                .map(item -> new CollectedSaleResponse(item.saleId(), item.label(), item.soldAt(),
                                        item.saleAmount(), item.openDebtAmount(), item.collectedAmount()))
                                .toList()
                ))
                .toList());
    }

    @GetMapping("/vat")
    public ResponseEntity<List<VatActivityResponse>> vat(
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(service.vatActivity(startDate, endDate).stream()
                .map(item -> new VatActivityResponse(
                        item.customerId(), item.label(), format(item.purchasedAt()), item.vatAmount(), item.reconstructed()
                ))
                .toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<DayCustomerActivityResponse> customer(
            @PathVariable("id") UUID id,
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        var view = service.customerActivity(id, startDate, endDate);
        return ResponseEntity.ok(new DayCustomerActivityResponse(
                view.customerId(),
                view.name(),
                view.sales().stream()
                        .map(item -> new SaleActivityResponse(
                                item.label(),
                                item.quantity(),
                                item.totalPrice(),
                                item.debt(),
                                format(item.soldAt())
                        ))
                        .toList(),
                view.sessions().stream()
                        .map(item -> new SessionActivityResponse(
                                item.sessionLabel(),
                                format(item.startedAt()),
                                format(item.endedAt())
                        ))
                        .toList(),
                view.gifts().stream()
                        .map(item -> new GiftActivityResponse(item.giftId(), item.label(), item.amount(), format(item.offeredAt())))
                        .toList(),
                view.totalCollected(),
                view.totalDebtCreated()
        ));
    }

    private String format(java.time.LocalDateTime value) {
        return value == null ? "-" : value.format(DATE_TIME_FORMATTER);
    }

}

