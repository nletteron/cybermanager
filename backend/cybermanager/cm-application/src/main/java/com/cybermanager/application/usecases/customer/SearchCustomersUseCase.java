package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.views.customer.CustomerView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.queries.customer.SearchCustomersQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
        var customers = query.visitDate() == null
                ? customerRepository.search(query.term(), type)
                : customerRepository.searchByVisitDate(query.term(), type, query.visitDate());
        var openDebtTotals = customers.isEmpty() ? Map.<CustomerId, Money>of()
                : debtRepository.findByCustomerIds(customers.stream().map(Customer::id).toList()).stream()
                        .filter(debt -> debt.status() == DebtStatus.OPEN)
                        .collect(Collectors.toMap(DebtRecord::customerId, DebtRecord::amount, Money::add));
        return customers.stream()
                .map(customer -> toView(customer, openDebtTotals.getOrDefault(customer.id(), Money.of("0"))))
                .toList();
    }

    private CustomerView toView(Customer customer, Money totalDebt) {
        return new CustomerView(customer.id().value(), customer.name(), customer.type().name(), customer.status().name(), customer.remainingMinutes(), totalDebt.amount());
    }

}
