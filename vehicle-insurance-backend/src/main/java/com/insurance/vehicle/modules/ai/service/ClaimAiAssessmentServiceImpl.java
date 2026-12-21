package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.common.enums.AuditAction;
import com.insurance.vehicle.common.enums.UserRole;
import com.insurance.vehicle.common.exception.ForbiddenException;
import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment;
import com.insurance.vehicle.modules.ai.dto.ClaimAiAssessmentResult;
import com.insurance.vehicle.modules.ai.dto.ClaimDamagePointDto;
import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.audit.service.AuditLogService;
import com.insurance.vehicle.modules.claim.dto.ClaimResponse;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.claim.entity.ClaimDamagePoint;
import com.insurance.vehicle.modules.claim.mapper.ClaimMapper;
import com.insurance.vehicle.modules.claim.repository.ClaimRepository;
import com.insurance.vehicle.modules.policy.entity.Policy;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ClaimAiAssessmentServiceImpl implements ClaimAiAssessmentService {
    private final ClaimRepository claimRepository;
    private final OpenAiClaimAssessmentClient openAiClaimAssessmentClient;
    private final OpenAiDamageVisionClient openAiDamageVisionClient;
    private final ClaimMapper claimMapper;
    private final AuditLogService auditLogService;
    private final AiFeedbackService aiFeedbackService;
    private final AiModeService aiModeService;
    private final LocalClaimAssessor localClaimAssessor;
    private final ClaimAssessmentService claimAssessmentService;

    public ClaimAiAssessmentServiceImpl(
            ClaimRepository claimRepository,
            OpenAiClaimAssessmentClient openAiClaimAssessmentClient,
            OpenAiDamageVisionClient openAiDamageVisionClient,
            ClaimMapper claimMapper,
            AuditLogService auditLogService,
            AiFeedbackService aiFeedbackService,
            AiModeService aiModeService,
            LocalClaimAssessor localClaimAssessor,
            ClaimAssessmentService claimAssessmentService
    ) {
        this.claimRepository = claimRepository;
        this.openAiClaimAssessmentClient = openAiClaimAssessmentClient;
        this.openAiDamageVisionClient = openAiDamageVisionClient;
        this.claimMapper = claimMapper;
        this.auditLogService = auditLogService;
        this.aiFeedbackService = aiFeedbackService;
        this.aiModeService = aiModeService;
        this.localClaimAssessor = localClaimAssessor;
        this.claimAssessmentService = claimAssessmentService;
    }

    @Override
    @Transactional
    public ClaimResponse assessClaim(UUID claimId, User currentUser, String mode) {
        boolean local = aiModeService.useLocal(mode);
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found with ID: " + claimId));
        verifyOwnershipOrAdmin(claim, currentUser);

        Policy policy = claim.getPolicy();
        PolicyExtractionResult terms = claimAssessmentService.latestPolicyTerms(policy);

        ClaimAiAssessmentResult ai;
        OpenAiDamageVisionClient.VisionAnalysisResponse vision = null;
        if (local) {
            ai = localClaimAssessor.assess(claim, policy, terms);
        } else {
            ai = openAiClaimAssessmentClient.assessClaim(claim, policy, terms, aiFeedbackService.buildPromptContext(claim),
                    claimAssessmentService.paymentSummary(policy));
            if (claim.getPhotos() != null && !claim.getPhotos().isEmpty()) {
                vision = openAiDamageVisionClient.analyzeDamagePhotos(claim);
            }
        }

        ClaimAssessment assessment = claimAssessmentService.assess(claim, ai, vision, local, terms);

        claim.setDamageEligibility(assessment.getEligibility());
        claim.setAiConfidence(assessment.getEligibilityMatchScore());
        if (assessment.getCosts() != null && assessment.getCosts().getAiEstimate() != null) {
            claim.setEstimatedAmount(assessment.getCosts().getAiEstimate());
        }

        claim.getDamagePoints().clear();
        if (ai.getDamagePoints() != null) {
            List<ClaimDamagePoint> points = new ArrayList<>();
            for (ClaimDamagePointDto dto : ai.getDamagePoints()) {
                points.add(ClaimDamagePoint.builder()
                        .claim(claim)
                        .area(dto.getArea() != null ? dto.getArea() : "General Body")
                        .severity(dto.getSeverity() != null ? dto.getSeverity() : "Medium")
                        .description(dto.getDescription() != null ? dto.getDescription() : "Damage point identified")
                        .build());
            }
            claim.getDamagePoints().addAll(points);
        }

        Claim saved = claimRepository.save(claim);
        auditLogService.record(currentUser, AuditAction.CREATE, "Claim", saved.getId().toString(), "127.0.0.1");
        return claimMapper.toResponse(saved);
    }

    private void verifyOwnershipOrAdmin(Claim claim, User currentUser) {
        if (currentUser == null) {
            throw new ForbiddenException("Unauthenticated user cannot assess claims");
        }
        boolean isAdmin = currentUser.getRole() == UserRole.ADMIN;
        boolean isOwner = claim != null
                && claim.getPolicy() != null
                && claim.getPolicy().getUser() != null
                && currentUser.getId() != null
                && currentUser.getId().equals(claim.getPolicy().getUser().getId());
        if (!isOwner && !isAdmin) {
            throw new ForbiddenException("You do not have permission to access or assess this claim");
        }
    }
}
