package com.cybermanager.domain.businessobjects.session;

import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.session.SessionId;
import com.cybermanager.domain.valueobjects.shared.Money;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

public record CafeSession(
        SessionId id,
        CustomerId customerId,
        String workstation,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        LocalDateTime pausedAt,
        boolean paid,
        int pausedSeconds,
        int consumedSeconds,
        Money calculatedPrice,
        Money connectionVatAmount,
        LocalDateTime paidAt,
        boolean vatExempt,
        boolean gifted,
        Integer debitedMinutes,
        Integer manualCreditMinutes
) {

    public CafeSession(SessionId id, CustomerId customerId, String workstation, LocalDateTime startedAt,
                       LocalDateTime endedAt, LocalDateTime pausedAt, boolean paid, int pausedSeconds,
                       int consumedSeconds, Money calculatedPrice, Money connectionVatAmount, LocalDateTime paidAt,
                       boolean vatExempt, boolean gifted) {
        this(id, customerId, workstation, startedAt, endedAt, pausedAt, paid, pausedSeconds, consumedSeconds,
                calculatedPrice, connectionVatAmount, paidAt, vatExempt, gifted, null, null);
    }

    public CafeSession(SessionId id, CustomerId customerId, String workstation, LocalDateTime startedAt,
                       LocalDateTime endedAt, LocalDateTime pausedAt, boolean paid, int pausedSeconds,
                       int consumedSeconds, Money calculatedPrice, Money connectionVatAmount, LocalDateTime paidAt) {
        this(id, customerId, workstation, startedAt, endedAt, pausedAt, paid, pausedSeconds, consumedSeconds,
                calculatedPrice, connectionVatAmount, paidAt, false, false);
    }

    public CafeSession(SessionId id, CustomerId customerId, String workstation, LocalDateTime startedAt,
                       LocalDateTime endedAt, LocalDateTime pausedAt, boolean paid, int pausedSeconds,
                       int consumedSeconds, Money calculatedPrice) {
        this(id, customerId, workstation, startedAt, endedAt, pausedAt, paid, pausedSeconds, consumedSeconds,
                calculatedPrice, null, null);
    }

    public CafeSession {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(customerId, "customerId is required");
        if (workstation == null || workstation.isBlank()) {
            throw new IllegalArgumentException("Workstation is required");
        }
        Objects.requireNonNull(startedAt, "startedAt is required");
        if (pausedSeconds < 0) {
            throw new IllegalArgumentException("Paused seconds cannot be negative");
        }
        if (consumedSeconds < 0) {
            throw new IllegalArgumentException("Consumed seconds cannot be negative");
        }
        if ((debitedMinutes != null && debitedMinutes < 0) || (manualCreditMinutes != null && manualCreditMinutes < 0)) {
            throw new IllegalArgumentException("Credit minutes cannot be negative");
        }
    }

    public static CafeSession start(CustomerId customerId, String workstation, LocalDateTime startedAt) {
        return new CafeSession(SessionId.newId(), customerId, workstation, startedAt, null, null, false, 0, 0, Money.of("0"));
    }

    public CafeSession pause(LocalDateTime pausedAt) {
        if (!active()) {
            throw new IllegalStateException("Cannot pause an ended session");
        }
        if (paused()) {
            throw new IllegalStateException("Session is already paused");
        }
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, pausedAt, paid, pausedSeconds, consumedSeconds, calculatedPrice);
    }

    public CafeSession resume(LocalDateTime resumedAt) {
        if (!paused()) {
            throw new IllegalStateException("Session is not paused");
        }
        int additionalPausedSeconds = (int) Math.max(0, Duration.between(pausedAt, resumedAt).getSeconds());
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, paid, pausedSeconds + additionalPausedSeconds, consumedSeconds, calculatedPrice);
    }

    public CafeSession stop(LocalDateTime endedAt, Money calculatedPrice, boolean paid) {
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, paid, pausedSecondsUntil(endedAt), consumedSecondsUntil(endedAt), calculatedPrice);
    }

    public CafeSession stop(LocalDateTime endedAt, ConnectionPrice price) {
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, false,
                pausedSecondsUntil(endedAt), consumedSecondsUntil(endedAt), price.grossPrice(), price.vatAmount(), null);
    }

    public CafeSession stop(LocalDateTime endedAt, ConnectionPrice price, int debitedMinutes) {
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, false,
                pausedSecondsUntil(endedAt), consumedSecondsUntil(endedAt), price.grossPrice(), price.vatAmount(),
                null, false, false, debitedMinutes, null);
    }

    public CafeSession adjustTime(int seconds, int creditMinutes) {
        if (active() || paid) {
            throw new IllegalStateException("Only a stopped unpaid session can be adjusted");
        }
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, false, pausedSeconds,
                seconds, calculatedPrice, connectionVatAmount, null, vatExempt, gifted, debitedMinutes, creditMinutes);
    }

    public CafeSession correctTime(int seconds, Integer debitedMinutes, ConnectionPrice price, Integer legacyCredit) {
        if (active() || paid) {
            throw new IllegalStateException("Only a stopped unpaid session can be adjusted");
        }
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, false, pausedSeconds,
                seconds, price.grossPrice(), price.vatAmount(), null, vatExempt, gifted, debitedMinutes, legacyCredit);
    }

    public static int roundUpMinutes(int seconds) {
        return (int) ((seconds + 59L) / 60);
    }

    public int minutesToCover() {
        return Math.max(0, roundUpMinutes(consumedSeconds) - (manualCreditMinutes == null ? 0 : manualCreditMinutes));
    }

    public int billableMinutes(int remainingMinutes) {
        return (int) Math.max(0, minutesToCover() - availableCreditMinutes(remainingMinutes));
    }

    public int creditAfterSettlement(int remainingMinutes) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, availableCreditMinutes(remainingMinutes) - minutesToCover()));
    }

    private long availableCreditMinutes(int remainingMinutes) {
        return (long) remainingMinutes + (debitedMinutes == null ? 0 : debitedMinutes);
    }

    public CafeSession markPaid() {
        if (!paid && endedAt == null) {
            throw new IllegalStateException("Cannot mark an active session as paid");
        }
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, true, pausedSeconds,
                consumedSeconds, calculatedPrice, connectionVatAmount, paidAt, vatExempt, gifted,
                debitedMinutes, manualCreditMinutes);
    }

    public CafeSession settle(Money price, Money vatAmount, LocalDateTime settledAt) {
        return settle(price, vatAmount, settledAt, false);
    }

    public CafeSession settle(Money price, Money vatAmount, LocalDateTime settledAt, boolean withoutVat) {
        return finishSettlement(price, withoutVat ? Money.of("0") : vatAmount, settledAt, withoutVat, false);
    }

    public CafeSession offer(LocalDateTime settledAt) {
        return finishSettlement(Money.of("0"), Money.of("0"), settledAt, true, true);
    }

    private CafeSession finishSettlement(Money price, Money vatAmount, LocalDateTime settledAt,
                                         boolean withoutVat, boolean asGift) {
        if (active() || paid) {
            throw new IllegalStateException("Only a stopped unpaid session can be settled");
        }
        return new CafeSession(id, customerId, workstation, startedAt, endedAt, null, true,
                pausedSeconds, consumedSeconds, price, vatAmount, Objects.requireNonNull(settledAt), withoutVat,
                asGift, debitedMinutes, manualCreditMinutes);
    }

    public boolean active() {
        return endedAt == null;
    }

    public boolean paused() {
        return pausedAt != null && active();
    }

    public int consumedSecondsUntil(LocalDateTime referenceTime) {
        long totalSeconds = Math.max(0, Duration.between(startedAt, referenceTime).getSeconds());
        return (int) Math.max(0, totalSeconds - pausedSecondsUntil(referenceTime));
    }

    public int consumedMinutesUntil(LocalDateTime referenceTime) {
        long effectiveSeconds = Math.max(0, consumedSecondsUntil(referenceTime));
        return (int) Math.max(1, (effectiveSeconds + 59) / 60);
    }

    private int pausedSecondsUntil(LocalDateTime referenceTime) {
        int result;

        if (!paused()) {
            result = pausedSeconds;
        } else {
            result = pausedSeconds + (int) Math.max(0, Duration.between(pausedAt, referenceTime).getSeconds());
        }

        return result;
    }

}

