package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.customer.CreateCustomerCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.subscription.SubscriptionOfferRepository;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class CreateCustomerUseCase {

    private final CustomerRepository customerRepository;
    private final SubscriptionOfferRepository subscriptionOfferRepository;
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;

    public CreateCustomerUseCase(
            CustomerRepository customerRepository,
            SubscriptionOfferRepository subscriptionOfferRepository,
            SaleRepository saleRepository,
            DebtRepository debtRepository
    ) {
        this.customerRepository = customerRepository;
        this.subscriptionOfferRepository = subscriptionOfferRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
    }

    public CustomerView execute(CreateCustomerCommand command) {
        Customer created;

        if ("SUBSCRIBER".equalsIgnoreCase(command.type())) {
            if (command.subscriptionOfferId() == null) {
                throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.SUBSCRIPTION_OFFER_REQUIRED, "Subscription offer is required");
            }
            var offer = subscriptionOfferRepository.findById(new SubscriptionOfferId(command.subscriptionOfferId()))
                    .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SUBSCRIPTION_OFFER_NOT_FOUND, "Subscription offer not found"));
            created = customerRepository.save(Customer.createWalkIn(command.name()).convertToSubscriber(offer.includedMinutes()));
            saleRepository.save(Sale.create(
                    created.id(),
                    SaleType.SUBSCRIPTION,
                    LocalDateTime.now(),
                    List.of(SaleLine.withVatRate(offer.name(), 1, offer.price(), offer.price(), offer.vatRate())),
                    offer.price()
            ));
        } else {
            created = customerRepository.save(Customer.createWalkIn(command.name()));
        }

        return toView(created);
    }

    private CustomerView toView(Customer customer) {
        var totalDebt = debtRepository.findByCustomerId(customer.id()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN)
                .map(DebtRecord::amount)
                .reduce(com.cybermanager.domain.valueobjects.shared.Money.of("0"), com.cybermanager.domain.valueobjects.shared.Money::add);
        return new CustomerView(customer.id().value(), customer.name(), customer.type().name(), customer.status().name(), customer.remainingMinutes(), totalDebt.amount());
    }

}
