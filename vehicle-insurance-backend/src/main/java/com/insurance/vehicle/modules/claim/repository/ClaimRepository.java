package com.insurance.vehicle.modules.claim.repository;

import com.insurance.vehicle.modules.claim.entity.Claim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClaimRepository extends JpaRepository<Claim, UUID> {
    List<Claim> findAllByPolicy_User_IdOrderByFiledDateDesc(UUID userId);

    List<Claim> findAllByOrderByFiledDateDesc();

    Optional<Claim> findByIdAndPolicy_User_Id(UUID id, UUID userId);

    boolean existsByClaimNumberIgnoreCase(String claimNumber);

    long countByPolicy_User_Id(UUID userId);

    long countByStatusIn(List<String> statuses);
}
