package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.subscription.SubscriptionOffer;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class DeleteSubscriptionSaleUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(DeleteSubscriptionSaleUseCase.class);

    private final SaleRepository saleRepository;
    private final SubscriptionOfferRepository subscriptionOfferRepository;
    private final CustomerRepository customerRepository;
    private final DebtRepository debtRepository;
    private final CafeSessionRepository sessionRepository;

    public DeleteSubscriptionSaleUseCase(SaleRepository saleRepository, SubscriptionOfferRepository subscriptionOfferRepository, CustomerRepository customerRepository, DebtRepository debtRepository, CafeSessionRepository sessionRepository) {

        this.saleRepository = saleRepository;
        this.subscriptionOfferRepository = subscriptionOfferRepository;
        this.customerRepository = customerRepository;
        this.debtRepository = debtRepository;
        this.sessionRepository = sessionRepository;
    }

    public void execute(UUID saleId) {
        var sale = saleRepository.findById(new SaleId(saleId))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SALE_NOT_FOUND, "Sale not found"));
        if (sale.type() != SaleType.SUBSCRIPTION) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SALE_NOT_SUBSCRIPTION, "Only subscription sales can be deleted");
        }
        if (sale.sessionId() == null) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SALE_SESSION_REQUIRED, "Sale is not linked to a session");
        }

        var session = sessionRepository.findById(new com.cybermanager.domain.valueobjects.session.SessionId(sale.sessionId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SESSION_NOT_FOUND, "Session not found"));
        if (session.endedAt() == null || session.paid()) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.SALE_DELETE_FORBIDDEN, "Subscription sale can only be deleted before payment");
        }

        var customer = customerRepository.findById(sale.customerId())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));
        int includedMinutes = sale.lines().stream()
                .mapToInt(line -> findIncludedMinutes(line.label()) * line.quantity())
                .sum();
        customerRepository.save(customer.removeSubscriptionMinutes(includedMinutes));

        debtRepository.findByCustomerId(customer.id()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN)
                .filter(debt -> debt.isForSale(sale.id()))
                .findFirst()
                .ifPresent(debt -> debtRepository.deleteById(debt.id()));

        saleRepository.deleteById(sale.id());
        LOGGER.info("Subscription sale deleted saleId={} customerId={} includedMinutes={}", sale.id().value(), customer.id().value(), includedMinutes);
    }

    private int findIncludedMinutes(String offerLabel) {
        return subscriptionOfferRepository.search(offerLabel, SubscriptionOfferStatus.ACTIVE).stream()
                .filter(offer -> offer.name().equalsIgnoreCase(offerLabel))
                .findFirst()
                .or(() -> subscriptionOfferRepository.search(offerLabel, SubscriptionOfferStatus.INACTIVE).stream()
                        .filter(offer -> offer.name().equalsIgnoreCase(offerLabel))
                        .findFirst())
                .map(SubscriptionOffer::includedMinutes)
                .orElse(0);
    }

}
