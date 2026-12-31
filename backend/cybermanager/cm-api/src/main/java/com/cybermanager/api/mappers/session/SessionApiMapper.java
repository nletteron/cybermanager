package com.cybermanager.api.mappers.session;

import com.cybermanager.api.dtos.session.AdjustSessionTimeRequest;
import com.cybermanager.api.dtos.session.GiftSessionRequest;
import com.cybermanager.api.dtos.session.PaySessionRequest;
import com.cybermanager.api.dtos.session.StartSessionRequest;
import com.cybermanager.domain.commands.session.*;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.exceptions.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Component
public class SessionApiMapper {

    public StartSessionCommand toStartSessionCommand(StartSessionRequest request) {
        return new StartSessionCommand(request.customerId(), request.customerName());
    }

    public StopSessionCommand toStopSessionCommand(UUID sessionId) {
        return new StopSessionCommand(sessionId);
    }

    public AdjustSessionTimeCommand toAdjustSessionTimeCommand(UUID sessionId, AdjustSessionTimeRequest request) {
        return new AdjustSessionTimeCommand(sessionId, toInteger(request.consumedSeconds()), toInteger(request.creditBalanceMinutes()));
    }

    private Integer toInteger(BigDecimal value) {
        Integer result = null;
        if (value != null) {
            try {
                result = value.intValueExact();
            } catch (ArithmeticException exception) {
                throw new DomainException(BusinessErrorType.VALIDATION, BusinessErrorCode.SESSION_TIME_ADJUSTMENT_INVALID,
                        "Saisissez un nombre entier de minutes ou de secondes.");
            }
        }
        return result;
    }

    public PaySessionCommand toPaySessionCommand(UUID sessionId, PaySessionRequest request) {
        return new PaySessionCommand(
                sessionId,
                request == null ? null : request.amountPaid(),
                request == null || request.subscriptionOfferIds() == null ? List.of() : request.subscriptionOfferIds(),
                request != null && request.createSubscriptionDebt(),
                request != null && request.withoutVat()
        );
    }

    public PaySessionAndCreateInvoiceCommand toPaySessionAndCreateInvoiceCommand(UUID sessionId, PaySessionRequest request) {
        return new PaySessionAndCreateInvoiceCommand(
                sessionId,
                request == null ? null : request.amountPaid(),
                request == null || request.subscriptionOfferIds() == null ? List.of() : request.subscriptionOfferIds(),
                request != null && request.createSubscriptionDebt(),
                request != null && request.withoutVat()
        );
    }

    public PaySessionCommand toGiftSessionCommand(UUID sessionId, GiftSessionRequest request) {
        return new PaySessionCommand(sessionId, null,
                request == null || request.subscriptionOfferIds() == null ? List.of() : request.subscriptionOfferIds(),
                false, true, true);
    }

    public PauseSessionCommand toPauseSessionCommand(UUID sessionId) {
        return new PauseSessionCommand(sessionId);
    }

    public ResumeSessionCommand toResumeSessionCommand(UUID sessionId) {
        return new ResumeSessionCommand(sessionId);
    }

    public RestartSessionsDayCommand toRestartSessionsDayCommand() {
        return new RestartSessionsDayCommand();
    }

}
