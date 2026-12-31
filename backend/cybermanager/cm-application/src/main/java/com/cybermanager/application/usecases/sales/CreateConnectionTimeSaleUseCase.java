package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.views.sales.SaleLineView;
import com.cybermanager.application.views.sales.SaleView;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.sales.CreateConnectionTimeSaleCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class CreateConnectionTimeSaleUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(CreateConnectionTimeSaleUseCase.class);

    private final SaleRepository saleRepository;
    private final ConnectionPricingRepository pricingRepository;
    private final DebtRepository debtRepository;
    private final CafeSessionRepository sessionRepository;

    public CreateConnectionTimeSaleUseCase(SaleRepository saleRepository, ConnectionPricingRepository pricingRepository, DebtRepository debtRepository, CafeSessionRepository sessionRepository) {

        this.saleRepository = saleRepository;
        this.pricingRepository = pricingRepository;
        this.debtRepository = debtRepository;
        this.sessionRepository = sessionRepository;
    }

    public SaleView execute(CreateConnectionTimeSaleCommand command) {
        LOGGER.info("Creating connection time sale customerId={} minutes={} createDebt={}", command.customerId(), command.minutes(), command.createDebt());
        var pricing = pricingRepository.getCurrentRule();
        var quote = pricing.quoteForMinutes(command.minutes());
        Money total = quote.grossPrice();
        var lines = List.of(new SaleLine("Temps de connexion " + command.minutes() + " min", 1, total, total, quote.vatAmount()));
        validateSessionLink(command.customerId(), command.sessionId());
        var sale = saleRepository.save(Sale.create(new CustomerId(command.customerId()), command.sessionId(), SaleType.CONNECTION_TIME, LocalDateTime.now(), lines, total));
        createDebtIfRequested(command.customerId(), command.createDebt(), debtLabelForSale(sale), total, sale);
        LOGGER.debug("Connection time pricing computed customerId={} minutes={} total={}", command.customerId(), command.minutes(), total.amount());
        return toView(sale);
    }

    private void createDebtIfRequested(java.util.UUID customerId, boolean createDebt, String label, Money amount, Sale sale) {
        if (createDebt && amount.amount().signum() > 0) {
            debtRepository.save(DebtRecord.createForSale(new CustomerId(customerId), label, amount, LocalDateTime.now(), sale.id().value()));
            LOGGER.info("Debt created from sale customerId={} amount={} label={}", customerId, amount.amount(), label);
        }
    }

    private void validateSessionLink(java.util.UUID customerId, java.util.UUID sessionId) {
        if (sessionId != null) {
            var session = sessionRepository.findByIdForUpdate(new com.cybermanager.domain.valueobjects.session.SessionId(sessionId))
                    .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
            if (!session.customerId().equals(new CustomerId(customerId))) {
                throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SESSION_CUSTOMER_MISMATCH, "Session does not belong to customer");
            }
            if (session.gifted()) {
                throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SESSION_ALREADY_PAID, "Session is already paid");
            }
        }
    }

    private String debtLabelForSale(Sale sale) {
        return switch (sale.type()) {
            case PRODUCTS -> sale.lines().stream()
                    .map(line -> line.quantity() + " x " + line.label())
                    .reduce((left, right) -> left + ", " + right)
                    .map(label -> label + " du " + DateTimeLabelFormatter.format(sale.soldAt()))
                    .orElse("Vente produits du " + DateTimeLabelFormatter.format(sale.soldAt()));
            case SUBSCRIPTION -> "Vente abonnement du " + DateTimeLabelFormatter.format(sale.soldAt());
            case CONNECTION_TIME -> "Vente temps du " + DateTimeLabelFormatter.format(sale.soldAt());
        };
    }

    private SaleView toView(Sale sale) {
        return new SaleView(
                sale.id().value(),
                sale.customerId().value(),
                sale.type().name(),
                sale.soldAt(),
                sale.lines().stream().map(line -> new SaleLineView(line.label(), line.quantity(), line.unitPrice().amount(), line.totalPrice().amount())).toList(),
                sale.totalAmount().amount()
        );
    }

}
