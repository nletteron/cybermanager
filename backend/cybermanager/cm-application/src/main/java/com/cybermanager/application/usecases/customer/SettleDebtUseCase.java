package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.commands.customer.SettleDebtCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.valueobjects.customer.DebtId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class SettleDebtUseCase {

    private final DebtRepository debtRepository;

    public SettleDebtUseCase(
            DebtRepository debtRepository
    ) {

        this.debtRepository = debtRepository;
    }

    public void execute(SettleDebtCommand command) {
        var debt = debtRepository.findByIdForUpdate(new DebtId(command.debtId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.DEBT_NOT_FOUND, "Debt not found"));
        debtRepository.save(debt.settle(LocalDateTime.now(), command.comment()));
    }

}
