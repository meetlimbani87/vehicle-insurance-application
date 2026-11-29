package com.insurance.vehicle.modules.ai.repository;

import com.insurance.vehicle.modules.ai.entity.ClaimAssessmentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClaimAssessmentRepository extends JpaRepository<ClaimAssessmentRecord, UUID> {
    Optional<ClaimAssessmentRecord> findByClaimId(UUID claimId);
}
