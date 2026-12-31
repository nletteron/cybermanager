package com.cybermanager.infrastructure.out.adapters.persistences.repositories.session;

import com.cybermanager.infrastructure.out.entities.session.CafeSessionJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CafeSessionJpaRepository extends JpaRepository<CafeSessionJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from CafeSessionJpaEntity session where session.id = :id")
    Optional<CafeSessionJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from CafeSessionJpaEntity session where session.paid = false or session.paid is null order by session.id")
    List<CafeSessionJpaEntity> findUnpaidForUpdate();

    List<CafeSessionJpaEntity> findByStartedAtBetween(LocalDateTime start, LocalDateTime end);

    List<CafeSessionJpaEntity> findByStartedAtGreaterThanEqualAndStartedAtLessThan(LocalDateTime start, LocalDateTime endExclusive);

    @Query("""
            select session from CafeSessionJpaEntity session
            where session.paid = true and session.gifted = false and session.calculatedPrice > 0
              and ((session.paidAt >= :start and session.paidAt < :endExclusive)
                or (session.paidAt is null and session.endedAt >= :start and session.endedAt < :endExclusive))
            """)
    List<CafeSessionJpaEntity> findChargedSessions(@Param("start") LocalDateTime start, @Param("endExclusive") LocalDateTime endExclusive);

    List<CafeSessionJpaEntity> findByEndedAtIsNull();

    List<CafeSessionJpaEntity> findByCustomerIdInOrderByStartedAtDesc(List<UUID> customerIds);

    void deleteByCustomerIdIn(List<UUID> customerIds);

}

