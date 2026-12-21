package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.claim.dto.ClaimResponse;
import com.insurance.vehicle.modules.user.entity.User;

import java.util.UUID;

public interface ClaimAiAssessmentService {
    default ClaimResponse assessClaim(UUID claimId, User currentUser) {
        return assessClaim(claimId, currentUser, null);
    }

    ClaimResponse assessClaim(UUID claimId, User currentUser, String mode);
}
