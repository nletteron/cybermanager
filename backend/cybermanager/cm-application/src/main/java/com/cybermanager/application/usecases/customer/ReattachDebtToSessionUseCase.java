package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.customer.ReattachDebtToSessionCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.DebtId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.session.SessionId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class ReattachDebtToSessionUseCase {

    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;
    private final CafeSessionRepository sessionRepository;

    public ReattachDebtToSessionUseCase(
            SaleRepository saleRepository,
            DebtRepository debtRepository,
            CafeSessionRepository sessionRepository
    ) {

        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
        this.sessionRepository = sessionRepository;
    }

    public void execute(ReattachDebtToSessionCommand command) {
        var session = sessionRepository.findByIdForUpdate(new SessionId(command.sessionId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
        var debt = debtRepository.findByIdForUpdate(new DebtId(command.debtId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.DEBT_NOT_FOUND, "Debt not found"));
        if (debt.status() != DebtStatus.OPEN) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.DEBT_ALREADY_SETTLED, "Debt is already settled");
        }
        if (!session.customerId().equals(debt.customerId())) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_CUSTOMER_MISMATCH, "Debt does not belong to the same customer");
        }
        if (session.endedAt() != null && session.paid()) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_PAID, "Cannot reattach debt to a paid session");
        }

        debtRepository.save(debt.settle(LocalDateTime.now(), "Reintegree a la session " + session.id().value()));
        var existingSale = debt.saleId() == null
                ? java.util.Optional.<Sale>empty()
                : saleRepository.findById(new com.cybermanager.domain.valueobjects.sales.SaleId(debt.saleId()));

        if (existingSale.isPresent()) {
            var sale = existingSale.get();
            saleRepository.save(new Sale(
                    sale.id(),
                    sale.customerId(),
                    session.id().value(),
                    sale.type(),
                    sale.soldAt(),
                    sale.lines(),
                    sale.totalAmount(),
                    sale.vatExemptSessionId()
            ));
        } else {
            var soldAt = LocalDateTime.now();
            saleRepository.save(Sale.create(
                    debt.customerId(),
                    session.id().value(),
                    saleTypeForDebtLabel(debt.label()),
                    soldAt,
                    saleLinesForDebt(debt),
                    debt.amount()
            ));
        }
    }

    private SaleType saleTypeForDebtLabel(String debtLabel) {
        SaleType result;

        if (debtLabel.startsWith("Vente abonnement du ")) {
            result = SaleType.SUBSCRIPTION;
        } else if (debtLabel.startsWith("Vente temps du ") || debtLabel.startsWith("Session du ")) {
            result = SaleType.CONNECTION_TIME;
        } else {
            result = SaleType.PRODUCTS;
        }

        return result;
    }

    private List<SaleLine> saleLinesForDebt(DebtRecord debt) {
        List<SaleLine> result;

        if (debt.label().startsWith("Vente abonnement du ")) {
            result = List.of(new SaleLine("Abonnement", 1, debt.amount(), debt.amount()));
        } else if (debt.label().startsWith("Vente temps du ") || debt.label().startsWith("Session du ")) {
            result = List.of(new SaleLine("Temps de connexion", 1, debt.amount(), debt.amount()));
        } else {
            String label = debt.label();
            int dateIndex = label.lastIndexOf(" du ");
            String productLabel = dateIndex > 0 ? label.substring(0, dateIndex) : label;
            result = List.of(new SaleLine(productLabel, 1, debt.amount(), debt.amount()));
        }

        return result;
    }

}
