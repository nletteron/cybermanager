package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.GiftSessionEntryCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.session.SessionId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class GiftSessionEntryUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(GiftSessionEntryUseCase.class);

    private final CafeSessionRepository sessions;
    private final SaleRepository sales;
    private final DebtRepository debts;

    public GiftSessionEntryUseCase(CafeSessionRepository sessions, SaleRepository sales, DebtRepository debts) {
        this.sessions = sessions;
        this.sales = sales;
        this.debts = debts;
    }

    public void execute(GiftSessionEntryCommand command) {
        var session = sessions.findByIdForUpdate(new SessionId(command.sessionId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
        if (session.paid()) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_PAID, "Session is already paid");
        }

        LocalDateTime now = LocalDateTime.now();
        if (command.debtId() != null) {
            var debt = debts.findByIdForUpdate(new DebtId(command.debtId()))
                    .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.DEBT_NOT_FOUND, "Debt not found"));
            validateCustomer(session, debt.customerId());
            saveGift(debt, now);
        } else {
            offerPurchase(session, new SaleId(command.saleId()), now);
        }
        LOGGER.info("Session entry offered sessionId={} saleId={} debtId={}", command.sessionId(), command.saleId(), command.debtId());
    }

    private void offerPurchase(CafeSession session, SaleId saleId, LocalDateTime now) {
        var currentDebt = debts.findCurrentBySaleIdForUpdate(saleId);
        if (currentDebt.isPresent() && currentDebt.get().status() == DebtStatus.GIFT) {
            validateCustomer(session, currentDebt.get().customerId());
        } else {
            var sale = sales.findById(saleId)
                    .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SALE_NOT_FOUND, "Sale not found"));
            validateCustomer(session, sale.customerId());
            validatePurchaseSession(session, sale);
            if (currentDebt.isPresent()) {
                var debt = currentDebt.get();
                validateCustomer(session, debt.customerId());
                saveGift(debt, now);
            } else {
                debts.save(DebtRecord.giftForSale(sale, now));
            }
        }
    }

    private void saveGift(DebtRecord debt, LocalDateTime offeredAt) {
        if (debt.status() != DebtStatus.GIFT) {
            debts.save(debt.offer(offeredAt));
        }
    }

    private void validateCustomer(CafeSession session, CustomerId customerId) {
        if (!session.customerId().equals(customerId)) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_CUSTOMER_MISMATCH, "Entry does not belong to the session customer");
        }
    }

    private void validatePurchaseSession(CafeSession session, Sale sale) {
        boolean belongsToSession = sale.sessionId() == null
                ? !sale.soldAt().isBefore(session.startedAt())
                    && (session.endedAt() == null || !sale.soldAt().isAfter(session.endedAt()))
                : session.id().value().equals(sale.sessionId());
        if (!belongsToSession) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_CUSTOMER_MISMATCH, "Sale does not belong to this session");
        }
    }

}
