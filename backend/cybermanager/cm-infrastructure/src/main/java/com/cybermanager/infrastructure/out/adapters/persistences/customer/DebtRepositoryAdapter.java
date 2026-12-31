package com.cybermanager.infrastructure.out.adapters.persistences.customer;

import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer.DebtJpaRepository;
import com.cybermanager.infrastructure.out.entities.customer.DebtJpaEntity;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class DebtRepositoryAdapter implements DebtRepository {

    private final DebtJpaRepository repository;

    public DebtRepositoryAdapter(DebtJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public DebtRecord save(DebtRecord debtRecord) {
        DebtJpaEntity entity = new DebtJpaEntity();
        entity.id = debtRecord.id().value();
        entity.customerId = debtRecord.customerId().value();
        entity.saleId = debtRecord.saleId();
        entity.label = debtRecord.label();
        entity.comment = debtRecord.comment();
        entity.amount = debtRecord.amount().amount();
        entity.status = debtRecord.status().name();
        entity.createdAt = debtRecord.createdAt();
        entity.settledAt = debtRecord.settledAt();
        return toDomain(repository.save(entity));
    }

    @Override
    public Optional<DebtRecord> findById(DebtId debtId) {
        return repository.findById(debtId.value()).map(this::toDomain);
    }

    @Override
    public Optional<DebtRecord> findByIdForUpdate(DebtId debtId) {
        return repository.findByIdForUpdate(debtId.value()).map(this::toDomain);
    }

    @Override
    public Optional<DebtRecord> findCurrentBySaleIdForUpdate(SaleId saleId) {
        return repository.findCurrentBySaleIdForUpdate(saleId.value()).map(this::toDomain);
    }

    @Override
    public void deleteById(DebtId debtId) {
        repository.deleteById(debtId.value());
    }

    @Override
    public void deleteByCustomerIds(List<CustomerId> customerIds) {
        repository.deleteByCustomerIdIn(customerIds.stream().map(CustomerId::value).toList());
    }

    @Override
    public List<DebtRecord> findByCustomerId(CustomerId customerId) {
        return repository.findByCustomerId(customerId.value()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<DebtRecord> findByCustomerIds(List<CustomerId> customerIds) {
        return repository.findByCustomerIdIn(customerIds.stream().map(CustomerId::value).toList()).stream().map(this::toDomain).toList();
    }

    @Override
    public List<DebtRecord> findOpenDebts() {
        return repository.findByStatus(DebtStatus.OPEN.name()).stream().map(this::toDomain).toList();
    }

    private DebtRecord toDomain(DebtJpaEntity entity) {
        return new DebtRecord(
                new DebtId(entity.id),
                new CustomerId(entity.customerId),
                entity.label,
                entity.comment,
                new Money(entity.amount),
                DebtStatus.valueOf(entity.status),
                entity.createdAt,
                entity.settledAt,
                entity.saleId
        );
    }

}


