package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.session.AdjustedSessionTime;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.RestartSessionsDayCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class RestartSessionsDayUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(RestartSessionsDayUseCase.class);

    private final CafeSessionRepository sessionRepository;
    private final CustomerRepository customerRepository;
    private final ConnectionPricingRepository connectionPricingRepository;
    private final DebtRepository debtRepository;
    private final SaleRepository saleRepository;

    public RestartSessionsDayUseCase(
            CafeSessionRepository sessionRepository,
            CustomerRepository customerRepository,
            ConnectionPricingRepository connectionPricingRepository,
            DebtRepository debtRepository,
            SaleRepository saleRepository
    ) {

        this.sessionRepository = sessionRepository;
        this.customerRepository = customerRepository;
        this.connectionPricingRepository = connectionPricingRepository;
        this.debtRepository = debtRepository;
        this.saleRepository = saleRepository;
    }

    public int execute(RestartSessionsDayCommand command) {
        var sessionsToClose = sessionRepository.findUnpaidForUpdate();

        for (var session : sessionsToClose) {
            var customer = customerRepository.findById(session.customerId())
                    .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));
            var closedSession = closeSessionForDayEnd(session, customer);
            var price = new ConnectionPrice(closedSession.calculatedPrice(), closedSession.connectionVatAmount());
            if (closedSession.manualCreditMinutes() != null) {
                price = AdjustedSessionTime.quote(closedSession, customer, connectionPricingRepository);
                var adjustedCustomer = AdjustedSessionTime.settleCredit(closedSession, customer);
                if (!adjustedCustomer.equals(customer)) {
                    customerRepository.save(adjustedCustomer);
                }
            }
            if (price.grossPrice().amount().signum() > 0) {
                debtRepository.save(DebtRecord.create(
                        customer.id(),
                        sessionDebtLabel(customer.type(), closedSession.startedAt()),
                        price.grossPrice(),
                        LocalDateTime.now()
                ));
            }
            createDebtsForSessionSales(closedSession, customer);
            sessionRepository.save(closedSession.settle(price.grossPrice(), price.vatAmount(), LocalDateTime.now()));
        }
        LOGGER.info("Sessions day restart executed archivedSessionCount={}", sessionsToClose.size());
        return sessionsToClose.size();
    }

    private String sessionDebtLabel(CustomerType customerType, LocalDateTime startedAt) {
        return customerType == CustomerType.SUBSCRIBER
                ? "Depassement abonnement du " + DateTimeLabelFormatter.format(startedAt)
                : "Session du " + DateTimeLabelFormatter.format(startedAt);
    }

    private CafeSession closeSessionForDayEnd(CafeSession session, Customer customer) {
        CafeSession result = session;

        if (session.endedAt() == null) {
            LocalDateTime stoppedAt = LocalDateTime.now();
            ConnectionPrice price = new ConnectionPrice(Money.of("0"), Money.of("0"));
            if (customer.type() == CustomerType.WALK_IN) {
                ConnectionPricingRule pricing = connectionPricingRepository.getCurrentRule();
                int minutes = session.consumedMinutesUntil(stoppedAt);
                price = pricing.quoteForMinutes(minutes);
            } else {
                int consumedMinutes = session.consumedMinutesUntil(stoppedAt);
                int availableMinutes = customer.remainingMinutes();
                int overtimeMinutes = Math.max(0, consumedMinutes - availableMinutes);
                if (overtimeMinutes > 0) {
                    ConnectionPricingRule pricing = connectionPricingRepository.getCurrentRule();
                    price = pricing.quoteForMinutes(overtimeMinutes);
                }
                customerRepository.save(customer.deductMinutes(consumedMinutes));
            }
            result = session.stop(stoppedAt, price);
        }

        return result;
    }

    private void createDebtsForSessionSales(CafeSession session, Customer customer) {
        LocalDateTime referenceTime = session.endedAt() == null ? LocalDateTime.now() : session.endedAt();
        var existingOpenDebts = debtRepository.findByCustomerId(customer.id()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN)
                .toList();
        saleRepository.findByCustomerId(customer.id()).stream()
                .filter(sale -> session.id().value().equals(sale.sessionId())
                        || (sale.sessionId() == null
                        && !sale.soldAt().isBefore(session.startedAt())
                        && !sale.soldAt().isAfter(referenceTime)))
                .filter(sale -> existingOpenDebts.stream().noneMatch(debt ->
                        debt.isForSale(sale.id())))
                .forEach(sale -> debtRepository.save(DebtRecord.createForSale(
                        sale.customerId(),
                        debtLabelForSale(sale),
                        sale.totalAmount(),
                        LocalDateTime.now(), sale.id().value())));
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

}
