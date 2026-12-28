package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.views.customer.CustomerView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.queries.customer.SearchCustomersQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class SearchCustomersUseCase {

    private final CustomerRepository customerRepository;
    private final DebtRepository debtRepository;

    public SearchCustomersUseCase(
            CustomerRepository customerRepository,
            DebtRepository debtRepository
    ) {
        this.customerRepository = customerRepository;
        this.debtRepository = debtRepository;
    }

    @Transactional(readOnly = true)
    public List<CustomerView> execute(SearchCustomersQuery query) {
        CustomerType type = query.type() == null || query.type().isBlank() ? null : CustomerType.valueOf(query.type().toUpperCase());
        return customerRepository.search(query.term(), type).stream().map(this::toView).toList();
    }

    private CustomerView toView(Customer customer) {
        var totalDebt = debtRepository.findByCustomerId(customer.id()).stream()
                .filter(debt -> debt.status() == DebtStatus.OPEN)
                .map(DebtRecord::amount)
                .reduce(com.cybermanager.domain.valueobjects.shared.Money.of("0"), com.cybermanager.domain.valueobjects.shared.Money::add);
        return new CustomerView(customer.id().value(), customer.name(), customer.type().name(), customer.status().name(), customer.remainingMinutes(), totalDebt.amount());
    }

}
