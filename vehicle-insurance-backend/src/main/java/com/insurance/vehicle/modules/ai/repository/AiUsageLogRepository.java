package com.insurance.vehicle.modules.ai.repository;

import com.insurance.vehicle.modules.ai.entity.AiUsageLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, UUID> {
    List<AiUsageLog> findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(LocalDateTime since);

    List<AiUsageLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select l from AiUsageLog l where l.success = true and l.limitTokens is not null order by l.createdAt desc")
    List<AiUsageLog> findLatestWithRateLimit(Pageable pageable);

    default Optional<AiUsageLog> latestRateLimitSnapshot() {
        return findLatestWithRateLimit(Pageable.ofSize(1)).stream().findFirst();
    }
}
