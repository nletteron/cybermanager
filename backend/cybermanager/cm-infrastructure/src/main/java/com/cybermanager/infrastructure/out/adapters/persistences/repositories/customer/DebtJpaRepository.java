package com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer;

import com.cybermanager.infrastructure.out.entities.customer.DebtJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DebtJpaRepository extends JpaRepository<DebtJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select debt from DebtJpaEntity debt where debt.id = :id")
    Optional<DebtJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select debt from DebtJpaEntity debt where debt.saleId = :saleId and debt.status in ('OPEN', 'GIFT')")
    Optional<DebtJpaEntity> findCurrentBySaleIdForUpdate(@Param("saleId") UUID saleId);

    List<DebtJpaEntity> findByCustomerId(UUID customerId);

    List<DebtJpaEntity> findByCustomerIdIn(List<UUID> customerIds);

    List<DebtJpaEntity> findByStatus(String status);

    @Query("select distinct debt.customerId from DebtJpaEntity debt where debt.status = 'GIFT' and debt.settledAt >= :start and debt.settledAt < :end")
    List<UUID> findCustomersWithGifts(@Param("start") LocalDateTime start, @Param("end") LocalDateTime endExclusive);

    void deleteByCustomerIdIn(List<UUID> customerIds);

}
