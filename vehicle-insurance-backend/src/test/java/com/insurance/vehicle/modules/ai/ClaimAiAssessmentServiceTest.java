package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.common.enums.UserRole;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.common.exception.ForbiddenException;
import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment;
import com.insurance.vehicle.modules.ai.dto.ClaimAiAssessmentResult;
import com.insurance.vehicle.modules.ai.dto.ClaimDamagePointDto;
import com.insurance.vehicle.modules.ai.service.*;
import com.insurance.vehicle.modules.audit.service.AuditLogService;
import com.insurance.vehicle.modules.claim.dto.ClaimResponse;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.claim.mapper.ClaimMapper;
import com.insurance.vehicle.modules.claim.repository.ClaimRepository;
import com.insurance.vehicle.modules.policy.entity.Policy;
import com.insurance.vehicle.modules.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClaimAiAssessmentServiceTest {
    @Mock private ClaimRepository claimRepository;
    @Mock private OpenAiClaimAssessmentClient openAiClaimAssessmentClient;
    @Mock private OpenAiDamageVisionClient openAiDamageVisionClient;
    @Mock private ClaimMapper claimMapper;
    @Mock private AuditLogService auditLogService;
    @Mock private AiFeedbackService aiFeedbackService;
    @Mock private AiModeService aiModeService;
    @Mock private LocalClaimAssessor localClaimAssessor;
    @Mock private ClaimAssessmentService claimAssessmentService;

    @InjectMocks private ClaimAiAssessmentServiceImpl service;

    private User owner;
    private User otherUser;
    private Policy policy;
    private Claim claim;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(UUID.randomUUID()).email("owner@test.com").role(UserRole.USER).build();
        otherUser = User.builder().id(UUID.randomUUID()).email("other@test.com").role(UserRole.USER).build();
        policy = Policy.builder().id(UUID.randomUUID()).user(owner).policyNumber("POL-100").insuranceCompany("Test Insurer")
                .startDate(LocalDate.now().minusMonths(1)).endDate(LocalDate.now().plusMonths(11)).build();
        claim = Claim.builder().id(UUID.randomUUID()).claimNumber("CLM-2026-001").policy(policy)
                .accidentDate(LocalDate.now().minusDays(5)).filedDate(LocalDate.now().minusDays(2)).location("Mumbai")
                .description("Accident front bumper crack").vehicleMake("Honda").vehicleModel("City").registrationNo("GJ01AB1234")
                .status("Filed").damagePoints(new ArrayList<>()).build();
    }

    private ClaimAssessment assessment(int score, String eligibility, Integer aiEstimate) {
        return ClaimAssessment.builder().eligibilityMatchScore(score).eligibility(eligibility)
                .costs(ClaimAssessment.Costs.builder().aiEstimate(aiEstimate).build()).build();
    }

    @Test
    void assessClaim_apiMode_savesTheEngineResultOnTheClaim() {
        ClaimAiAssessmentResult ai = ClaimAiAssessmentResult.builder().eligibility("Eligible").confidence(0.9)
                .damagePoints(List.of(ClaimDamagePointDto.builder().area("Front Bumper").severity("Medium").description("crack").build())).build();
        when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(aiModeService.useLocal(any())).thenReturn(false);
        when(openAiClaimAssessmentClient.assessClaim(any(), any(), any(), any(), any())).thenReturn(ai);
        when(claimAssessmentService.assess(any(), any(), any(), eq(false), any())).thenReturn(assessment(82, "Needs Review", 15000));
        when(claimRepository.save(any(Claim.class))).thenAnswer(i -> i.getArgument(0));
        when(claimMapper.toResponse(any(Claim.class))).thenReturn(new ClaimResponse());

        assertNotNull(service.assessClaim(claim.getId(), owner));

        assertEquals("Needs Review", claim.getDamageEligibility());
        assertEquals(82, claim.getAiConfidence());
        assertEquals(15000, claim.getEstimatedAmount());
        assertEquals(1, claim.getDamagePoints().size());
        verify(openAiDamageVisionClient, never()).analyzeDamagePhotos(any());
        verify(auditLogService).record(eq(owner), any(), eq("Claim"), eq(claim.getId().toString()), any());
    }

    @Test
    void assessClaim_doesNotOverwriteAnExistingGarageQuotationOrSurveyorAmount() {
        claim.setGarageQuotationAmount(31000);
        claim.setSurveyorApprovedAmount(33000);
        when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(aiModeService.useLocal(any())).thenReturn(false);
        when(openAiClaimAssessmentClient.assessClaim(any(), any(), any(), any(), any())).thenReturn(new ClaimAiAssessmentResult());
        when(claimAssessmentService.assess(any(), any(), any(), eq(false), any())).thenReturn(assessment(70, "Needs Review", 37500));
        when(claimRepository.save(any(Claim.class))).thenAnswer(i -> i.getArgument(0));
        when(claimMapper.toResponse(any(Claim.class))).thenReturn(new ClaimResponse());

        service.assessClaim(claim.getId(), owner);

        assertEquals(37500, claim.getEstimatedAmount());
        assertEquals(31000, claim.getGarageQuotationAmount());
        assertEquals(33000, claim.getSurveyorApprovedAmount());
    }

    @Test
    void assessClaim_localMode_neverCallsTheAi() {
        when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(aiModeService.useLocal(any())).thenReturn(true);
        when(localClaimAssessor.assess(any(), any(), any())).thenReturn(new ClaimAiAssessmentResult());
        when(claimAssessmentService.assess(any(), any(), any(), eq(true), any())).thenReturn(assessment(60, "Needs Review", 14000));
        when(claimRepository.save(any(Claim.class))).thenAnswer(i -> i.getArgument(0));
        when(claimMapper.toResponse(any(Claim.class))).thenReturn(new ClaimResponse());

        service.assessClaim(claim.getId(), owner, "local");

        verifyNoInteractions(openAiClaimAssessmentClient, openAiDamageVisionClient);
    }

    @Test
    void assessClaim_whenAiFails_savesNothing() {
        when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
        when(aiModeService.useLocal(any())).thenReturn(false);
        when(openAiClaimAssessmentClient.assessClaim(any(), any(), any(), any(), any())).thenThrow(new AiProviderException("down"));

        assertThrows(AiProviderException.class, () -> service.assessClaim(claim.getId(), owner));
        verify(claimRepository, never()).save(any());
        verify(claimAssessmentService, never()).assess(any(), any(), any(), anyBoolean(), any());
    }

    @Test
    void assessClaim_ForbiddenUser_ThrowsForbiddenException() {
        when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
        assertThrows(ForbiddenException.class, () -> service.assessClaim(claim.getId(), otherUser));
        verify(claimRepository, never()).save(any());
    }

    @Test
    void assessClaim_NotFound_ThrowsResourceNotFoundException() {
        UUID randomId = UUID.randomUUID();
        when(claimRepository.findById(randomId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.assessClaim(randomId, owner));
    }
}
