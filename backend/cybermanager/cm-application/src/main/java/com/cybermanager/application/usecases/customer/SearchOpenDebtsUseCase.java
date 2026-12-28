package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerDebtSummaryView;
import com.cybermanager.application.views.customer.CustomerDebtView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.queries.customer.SearchOpenDebtsQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class SearchOpenDebtsUseCase {

    private final CustomerRepository customerRepository;
    private final DebtRepository debtRepository;

    public SearchOpenDebtsUseCase(
            CustomerRepository customerRepository,
            DebtRepository debtRepository
    ) {
        this.customerRepository = customerRepository;
        this.debtRepository = debtRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomerDebtSummaryView> execute(SearchOpenDebtsQuery query) {
        Map<CustomerId, List<DebtRecord>> debtsByCustomer = debtRepository.findOpenDebts().stream()
                .collect(Collectors.groupingBy(DebtRecord::customerId));

        return debtsByCustomer.entrySet().stream()
                .map(this::toDebtSummaryView)
                .sorted((left, right) -> right.totalOpenDebt().compareTo(left.totalOpenDebt()))
                .toList();
    }

    private CustomerDebtSummaryView toDebtSummaryView(Map.Entry<CustomerId, List<DebtRecord>> entry) {
        Customer customer = customerRepository.findById(entry.getKey())
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.CUSTOMER_NOT_FOUND, "Customer not found"));
        var total = entry.getValue().stream()
                .map(DebtRecord::amount)
                .reduce(com.cybermanager.domain.valueobjects.shared.Money.of("0"), com.cybermanager.domain.valueobjects.shared.Money::add);

        return new CustomerDebtSummaryView(
                customer.id().value(),
                customer.name(),
                customer.type().name(),
                total.amount(),
                entry.getValue().stream().map(this::toDebtView).toList()
        );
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
