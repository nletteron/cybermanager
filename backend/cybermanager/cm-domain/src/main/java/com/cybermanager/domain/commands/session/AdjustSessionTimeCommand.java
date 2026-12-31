package com.cybermanager.domain.commands.session;

import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.exceptions.DomainException;

import java.util.Objects;
import java.util.UUID;

public record AdjustSessionTimeCommand(UUID sessionId, Integer consumedSeconds, Integer creditBalanceMinutes) {

    private static final int MAX_CONSUMED_SECONDS = 7 * 24 * 60 * 60;

    public AdjustSessionTimeCommand {
        Objects.requireNonNull(sessionId, "sessionId is required");
        if ((consumedSeconds == null && creditBalanceMinutes == null)
                || (consumedSeconds != null && (consumedSeconds < 0 || consumedSeconds > MAX_CONSUMED_SECONDS))
                || (creditBalanceMinutes != null && creditBalanceMinutes < 0)) {
            throw new DomainException(BusinessErrorType.VALIDATION, BusinessErrorCode.SESSION_TIME_ADJUSTMENT_INVALID,
                    "Saisissez un crédit positif ou nul ou une durée comprise entre 0 et 7 jours.");
        }
    }

}
