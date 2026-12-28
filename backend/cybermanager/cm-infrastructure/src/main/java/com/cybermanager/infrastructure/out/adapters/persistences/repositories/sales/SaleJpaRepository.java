package com.cybermanager.infrastructure.out.adapters.persistences.repositories.sales;

import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface SaleJpaRepository extends JpaRepository<SaleJpaEntity, UUID> {

    List<SaleJpaEntity> findBySoldAtBetween(LocalDateTime start, LocalDateTime end);

    @EntityGraph(attributePaths = "lines")
    List<SaleJpaEntity> findBySoldAtGreaterThanEqualAndSoldAtLessThan(LocalDateTime start, LocalDateTime endExclusive);

    @EntityGraph(attributePaths = "lines")
    List<SaleJpaEntity> findByCustomerIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(
            UUID customerId, LocalDateTime start, LocalDateTime endExclusive
    );

    List<SaleJpaEntity> findByCustomerIdOrderBySoldAtDesc(UUID customerId);

    List<SaleJpaEntity> findByCustomerIdInOrderBySoldAtDesc(List<UUID> customerIds);

    void deleteByCustomerIdIn(List<UUID> customerIds);

}
