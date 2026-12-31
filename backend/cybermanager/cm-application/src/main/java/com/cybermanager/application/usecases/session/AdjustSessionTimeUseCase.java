package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.AdjustedSessionTime;
import com.cybermanager.application.services.session.SessionViewService;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.session.SessionView;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.AdjustSessionTimeCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdjustSessionTimeUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdjustSessionTimeUseCase.class);

    private final CafeSessionRepository sessions;
    private final CustomerRepository customers;
    private final ConnectionPricingRepository pricing;
    private final SessionViewService sessionViews;

    public AdjustSessionTimeUseCase(CafeSessionRepository sessions, CustomerRepository customers,
                                    ConnectionPricingRepository pricing, SessionViewService sessionViews) {
        this.sessions = sessions;
        this.customers = customers;
        this.pricing = pricing;
        this.sessionViews = sessionViews;
    }

    public SessionView execute(AdjustSessionTimeCommand command) {
        var session = sessions.findByIdForUpdate(new SessionId(command.sessionId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND,
                        "Session introuvable."));
        if (session.active()) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_NOT_STOPPED,
                    "Le compteur doit être arrêté pour ajuster le temps.");
        }
        if (session.paid()) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_PAID,
                    "Cette session est déjà réglée.");
        }

        var customer = customers.findById(session.customerId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND,
                        "Client introuvable."));
        var updatedSession = session;
        var updatedCustomer = customer;
        Integer legacyCredit = command.creditBalanceMinutes() == null && session.manualCreditMinutes() != null
                && session.manualCreditMinutes() > 0 ? session.manualCreditMinutes() : null;
        int debited = session.debitedMinutes() == null ? 0 : session.debitedMinutes();
        if (command.consumedSeconds() != null && command.consumedSeconds() != session.consumedSeconds()) {
            int seconds = command.consumedSeconds();
            int minutes = Math.max(0, CafeSession.roundUpMinutes(seconds) - (legacyCredit == null ? 0 : legacyCredit));
            int newDebit = 0;
            if (customer.type() == CustomerType.SUBSCRIBER) {
                long available = (long) customer.remainingMinutes() + debited;
                newDebit = (int) Math.min(minutes, available);
                updatedCustomer = customer.withRemainingMinutes(checkedBalance(available - newDebit));
            }
            var price = AdjustedSessionTime.quote(minutes - newDebit, pricing);
            updatedSession = session.correctTime(seconds, newDebit, price, legacyCredit);
        } else if (command.creditBalanceMinutes() != null && command.creditBalanceMinutes() != customer.remainingMinutes()
                && session.manualCreditMinutes() != null) {
            int billable = Math.max(0, CafeSession.roundUpMinutes(session.consumedSeconds()) - debited);
            var price = AdjustedSessionTime.quote(billable, pricing);
            updatedSession = session.correctTime(session.consumedSeconds(), session.debitedMinutes(), price, null);
        }

        if (command.creditBalanceMinutes() != null) {
            int balance = command.creditBalanceMinutes();
            updatedCustomer = balance > 0 && customer.type() == CustomerType.WALK_IN
                    ? customer.convertToSubscriber(balance)
                    : customer.withRemainingMinutes(balance);
        }
        if (!updatedCustomer.equals(customer)) {
            updatedCustomer = customers.save(updatedCustomer);
        }
        if (!updatedSession.equals(session)) {
            updatedSession = sessions.save(updatedSession);
        }
        LOGGER.info("Stopped session time adjusted sessionId={} consumedSeconds={} creditBalanceMinutes={}",
                session.id().value(), updatedSession.consumedSeconds(), updatedCustomer.remainingMinutes());
        return sessionViews.toView(updatedSession, updatedCustomer);
    }

    private int checkedBalance(long minutes) {
        if (minutes > Integer.MAX_VALUE) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SESSION_TIME_ADJUSTMENT_INVALID,
                    "Le solde de crédit dépasse la capacité autorisée.");
        }
        return (int) minutes;
    }

}
