package com.insurance.vehicle.modules.policy.repository;

import com.insurance.vehicle.modules.policy.entity.Policy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PolicyRepository extends JpaRepository<Policy, UUID> {
    boolean existsByPolicyNumberIgnoreCase(String policyNumber);

    List<Policy> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Policy> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);

    @Query("SELECT COALESCE(SUM(p.premiumAmount), 0) FROM Policy p")
    long sumAllPremiums();
}
