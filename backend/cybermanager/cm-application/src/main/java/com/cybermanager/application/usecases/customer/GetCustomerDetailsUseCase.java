package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerDebtView;
import com.cybermanager.application.views.customer.CustomerDetailsView;
import com.cybermanager.application.views.customer.CustomerSaleView;
import com.cybermanager.application.views.sales.SaleLineView;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.queries.customer.GetCustomerDetailsQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class GetCustomerDetailsUseCase {

    private final CustomerRepository customerRepository;
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;

    public GetCustomerDetailsUseCase(
            CustomerRepository customerRepository,
            SaleRepository saleRepository,
            DebtRepository debtRepository
    ) {
        this.customerRepository = customerRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
    }

    @Transactional(readOnly = true)
    public CustomerDetailsView execute(GetCustomerDetailsQuery query) {
        var customer = customerRepository.findById(new CustomerId(query.customerId()))
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));
        var sales = saleRepository.findByCustomerId(customer.id()).stream()
                .collect(Collectors.toMap(Sale::id, Function.identity(), (left, right) -> left, LinkedHashMap::new))
                .values()
                .stream()
                .toList();
        String currentSubscription = sales.stream()
                .filter(sale -> sale.type() == SaleType.SUBSCRIPTION)
                .findFirst()
                .map(sale -> sale.lines().isEmpty() ? "Abonnement actif" : sale.lines().getFirst().label())
                .orElse(null);

        return new CustomerDetailsView(
                customer.id().value(),
                customer.name(),
                customer.type().name(),
                customer.status().name(),
                customer.remainingMinutes(),
                currentSubscription,
                sales.stream().map(this::toSaleView).toList(),
                debtRepository.findByCustomerId(customer.id()).stream().map(this::toDebtView).toList()
        );
    }

    private CustomerSaleView toSaleView(Sale sale) {
        String debtLabel = debtLabelForSale(sale);
        String label = sale.lines().isEmpty() ? sale.type().name() : sale.lines().stream().map(SaleLine::label).reduce((first, second) -> first + ", " + second).orElse(sale.type().name());
        var openDebt = debtRepository.findByCustomerId(sale.customerId()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN && debt.isForSale(sale.id()))
                .findFirst();
        return new CustomerSaleView(sale.id().value(), sale.sessionId(), sale.type().name(), label, debtLabel, sale.soldAt(),
                sale.totalAmount().amount(), openDebt.isPresent(), openDebt.map(debt -> debt.id().value()).orElse(null),
                sale.lines().stream().map(line -> new SaleLineView(line.label(), line.quantity(),
                        line.unitPrice().amount(), line.totalPrice().amount())).toList());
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

    private CustomerDebtView toDebtView(DebtRecord debtRecord) {
        return new CustomerDebtView(
                debtRecord.id().value(),
                debtRecord.label(),
                debtRecord.comment(),
                debtRecord.amount().amount(),
                debtRecord.status().name(),
                debtRecord.createdAt(),
                debtRecord.settledAt()
        );
    }

}
