package com.cybermanager.infrastructure.out.adapters.persistences.repositories.sales;

import com.cybermanager.infrastructure.out.entities.sales.SaleJpaEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaleJpaRepository extends JpaRepository<SaleJpaEntity, UUID> {

    String NOT_GIFTED = "not exists (select 1 from DebtJpaEntity debt where debt.saleId = sale.id and debt.status = 'GIFT')";

    @Query("select sale from SaleJpaEntity sale where sale.id = :id and " + NOT_GIFTED)
    Optional<SaleJpaEntity> findNonGiftedById(@Param("id") UUID id);

    @Modifying(flushAutomatically = true)
    @Query("""
            update SaleJpaEntity sale
            set sale.vatExemptSessionId = :sessionId
            where sale.id in :saleIds and sale.vatExemptSessionId is null
            """)
    void excludeFromVat(@Param("saleIds") List<UUID> saleIds, @Param("sessionId") UUID sessionId);

    @Query("select sale from SaleJpaEntity sale where sale.soldAt between :start and :end and " + NOT_GIFTED)
    List<SaleJpaEntity> findBySoldAtBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @EntityGraph(attributePaths = "lines")
    @Query("select sale from SaleJpaEntity sale where sale.soldAt >= :start and sale.soldAt < :end and " + NOT_GIFTED)
    List<SaleJpaEntity> findBySoldAtGreaterThanEqualAndSoldAtLessThan(@Param("start") LocalDateTime start,
                                                                     @Param("end") LocalDateTime endExclusive);

    @EntityGraph(attributePaths = "lines")
    @Query("select sale from SaleJpaEntity sale where sale.customerId = :customerId"
            + " and sale.soldAt >= :start and sale.soldAt < :end and " + NOT_GIFTED)
    List<SaleJpaEntity> findByCustomerIdAndSoldAtGreaterThanEqualAndSoldAtLessThan(
            @Param("customerId") UUID customerId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime endExclusive
    );

    @Query("select sale from SaleJpaEntity sale where sale.customerId = :customerId and "
            + NOT_GIFTED + " order by sale.soldAt desc")
    List<SaleJpaEntity> findByCustomerIdOrderBySoldAtDesc(@Param("customerId") UUID customerId);

    @Query("select sale from SaleJpaEntity sale where sale.customerId in :customerIds and "
            + NOT_GIFTED + " order by sale.soldAt desc")
    List<SaleJpaEntity> findByCustomerIdInOrderBySoldAtDesc(@Param("customerIds") List<UUID> customerIds);

    Optional<SaleJpaEntity> findFirstByCustomerIdAndTypeOrderBySoldAtDesc(UUID customerId, String type);

    void deleteByCustomerIdIn(List<UUID> customerIds);

}
