package com.insurance.vehicle.modules.claim.service;

import com.insurance.vehicle.modules.claim.dto.*;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface ClaimService {
    List<ClaimResponse> getClaims(User currentUser);

    ClaimResponse getClaimById(UUID id, User currentUser);

    List<ClaimTimelineResponse> getTimeline(UUID id, User currentUser);

    ClaimResponse createClaim(User currentUser, ClaimCreateRequest request, String ipAddress);

    ClaimResponse updateStatus(UUID id, User currentUser, ClaimStatusUpdateRequest request, String ipAddress);

    ClaimResponse updateActualAmount(UUID id, User currentUser, ClaimActualAmountRequest request, String ipAddress);

    ClaimResponse closeCase(UUID id, User currentUser, String ipAddress);

    ClaimResponse addNote(UUID id, User currentUser, ClaimNoteRequest request);

    ClaimResponse uploadPhotos(UUID id, User currentUser, List<MultipartFile> files);

    ClaimResponse setGarageQuotation(UUID id, User currentUser, ClaimCostEntryRequest request, String ipAddress);

    ClaimResponse setSurveyorApprovedAmount(UUID id, User currentUser, ClaimCostEntryRequest request, String ipAddress);

    ClaimResponse uploadDocuments(UUID id, User currentUser, List<MultipartFile> files);
}
