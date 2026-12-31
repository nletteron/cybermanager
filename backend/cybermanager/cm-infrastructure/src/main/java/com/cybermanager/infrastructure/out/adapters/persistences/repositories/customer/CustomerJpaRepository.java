package com.cybermanager.infrastructure.out.adapters.persistences.repositories.customer;

import com.cybermanager.infrastructure.out.entities.customer.CustomerJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface CustomerJpaRepository extends JpaRepository<CustomerJpaEntity, UUID> {

    List<CustomerJpaEntity> findAllByOrderByNameAsc();

    List<CustomerJpaEntity> findByNameContainingIgnoreCaseOrderByNameAsc(String name);

    List<CustomerJpaEntity> findByTypeOrderByNameAsc(String type);

    List<CustomerJpaEntity> findByTypeAndNameContainingIgnoreCaseOrderByNameAsc(String type, String name);

    @Query("""
            select customer from CustomerJpaEntity customer
            where customer.id in (
                select session.customerId from CafeSessionJpaEntity session
                where session.startedAt >= :start and session.startedAt < :endExclusive
                union
                select sale.customerId from SaleJpaEntity sale
                where sale.soldAt >= :start and sale.soldAt < :endExclusive
            )
            and (:type is null or customer.type = :type)
            and (:term = '' or locate(lower(:term), lower(customer.name)) > 0)
            order by customer.name, customer.id
            """)
    List<CustomerJpaEntity> findByVisitDate(
            @Param("start") LocalDateTime start,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("term") String term,
            @Param("type") String type
    );

}

