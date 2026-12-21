package com.insurance.vehicle.modules.ai.repository;

import com.insurance.vehicle.modules.ai.entity.AiFeedback;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiFeedbackRepository extends JpaRepository<AiFeedback, UUID> {
    Optional<AiFeedback> findByClaimId(UUID claimId);

    List<AiFeedback> findAllByOrderByUpdatedAtDesc(Pageable pageable);
}
