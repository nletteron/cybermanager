package com.cybermanager.infrastructure.out.entities.session;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "cm_sessions",
        indexes = {
                @Index(name = "idx_cm_sessions_customer_started_at", columnList = "customerId, startedAt"),
                @Index(name = "idx_cm_sessions_started_at", columnList = "startedAt"),
                @Index(name = "idx_cm_sessions_paid_at", columnList = "paidAt"),
                @Index(name = "idx_cm_sessions_ended_at", columnList = "endedAt"),
                @Index(name = "idx_cm_sessions_customer_ended_at", columnList = "customerId, endedAt"),
                @Index(name = "idx_cm_sessions_paid", columnList = "paid")
        }
)
public class CafeSessionJpaEntity {

    @Id
    public UUID id;
    public UUID customerId;
    public String workstation;
    public LocalDateTime startedAt;
    public LocalDateTime endedAt;
    public LocalDateTime pausedAt;
    public Boolean paid;
    public Integer pausedMinutes;
    public Integer pausedSeconds;
    public Integer consumedMinutes;
    public Integer consumedSeconds;
    public Integer debitedMinutes;
    public Integer manualCreditMinutes;
    public BigDecimal calculatedPrice;

    @Column(name = "connection_purchase_vat_amount", precision = 38, scale = 2)
    public BigDecimal connectionVatAmount;
    public LocalDateTime paidAt;

    @Column(name = "vat_exempt", nullable = false)
    public boolean vatExempt;

    @Column(nullable = false)
    public boolean gifted;

}

