package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.customer.CreateDebtFromSaleCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class CreateDebtFromSaleUseCase {

    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;

    public CreateDebtFromSaleUseCase(
            SaleRepository saleRepository,
            DebtRepository debtRepository
    ) {

        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
    }

    public void execute(CreateDebtFromSaleCommand command) {
        var sale = saleRepository.findById(new com.cybermanager.domain.valueobjects.sales.SaleId(command.saleId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SALE_NOT_FOUND, "Sale not found"));
        var existingOpenDebt = debtRepository.findByCustomerId(sale.customerId()).stream()
                .anyMatch(debt -> debt.status() == DebtStatus.OPEN
                        && debt.isForSale(sale.id()));
        if (existingOpenDebt) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SALE_ALREADY_IN_DEBT, "Sale is already in debt");
        }
        debtRepository.save(DebtRecord.createForSale(sale.customerId(), debtLabelForSale(sale), sale.totalAmount(), LocalDateTime.now(), sale.id().value()));
    }

    private String debtLabelForSale(Sale sale) {
        return switch (sale.type()) {
            case PRODUCTS -> sale.lines().stream()
                    .map(line -> line.quantity() + " x " + line.label())
                    .reduce((left, right) -> left + ", " + right)
                    .map(label -> label + " du " + com.cybermanager.application.services.shared.DateTimeLabelFormatter.format(sale.soldAt()))
                    .orElse("Vente produits du " + com.cybermanager.application.services.shared.DateTimeLabelFormatter.format(sale.soldAt()));
            case SUBSCRIPTION -> "Vente abonnement du " + com.cybermanager.application.services.shared.DateTimeLabelFormatter.format(sale.soldAt());
            case CONNECTION_TIME -> "Vente temps du " + com.cybermanager.application.services.shared.DateTimeLabelFormatter.format(sale.soldAt());
        };
    }

}
