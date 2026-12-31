package com.cybermanager.domain.ports.customer;

import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.CustomerType;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CustomerRepository {

    Customer save(Customer customer);

    Optional<Customer> findById(CustomerId customerId);

    List<Customer> findByIds(List<CustomerId> customerIds);

    void deleteByIds(List<CustomerId> customerIds);

    List<Customer> search(String term, CustomerType type);

    List<Customer> searchByVisitDate(String term, CustomerType type, LocalDate visitDate);

}

