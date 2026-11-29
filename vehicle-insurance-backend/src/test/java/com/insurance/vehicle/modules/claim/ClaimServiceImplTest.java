package com.insurance.vehicle.modules.claim;

import com.insurance.vehicle.common.enums.PolicyStatus;
import com.insurance.vehicle.common.enums.UserRole;
import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.ForbiddenException;
import com.insurance.vehicle.common.storage.LocalFileStorageService;
import com.insurance.vehicle.modules.ai.service.AiFeedbackService;
import com.insurance.vehicle.modules.ai.service.ClaimAssessmentService;
import com.insurance.vehicle.modules.audit.service.AuditLogService;
import com.insurance.vehicle.modules.claim.dto.*;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.claim.entity.ClaimTimelineEvent;
import com.insurance.vehicle.modules.claim.mapper.ClaimMapper;
import com.insurance.vehicle.modules.claim.repository.ClaimRepository;
import com.insurance.vehicle.modules.claim.repository.ClaimTimelineRepository;
import com.insurance.vehicle.modules.claim.service.ClaimServiceImpl;
import com.insurance.vehicle.modules.notification.service.NotificationService;
import com.insurance.vehicle.modules.policy.entity.Policy;
import com.insurance.vehicle.modules.policy.entity.Vehicle;
import com.insurance.vehicle.modules.policy.repository.PolicyRepository;
import com.insurance.vehicle.modules.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClaimServiceImplTest {

    @Mock private ClaimRepository claimRepository;
    @Mock private ClaimTimelineRepository timelineRepository;
    @Mock private PolicyRepository policyRepository;
    @Mock private ClaimMapper claimMapper;
    @Mock private AuditLogService auditLogService;
    @Mock private LocalFileStorageService fileStorageService;
    @Mock private NotificationService notificationService;
    @Mock private AiFeedbackService aiFeedbackService;
    @Mock private ClaimAssessmentService claimAssessmentService;

    @InjectMocks private ClaimServiceImpl service;

    private User owner;
    private User stranger;
    private User admin;
    private Policy policy;
    private Claim claim;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(UUID.randomUUID()).name("Owner").role(UserRole.USER).build();
        stranger = User.builder().id(UUID.randomUUID()).name("Stranger").role(UserRole.USER).build();
        admin = User.builder().id(UUID.randomUUID()).name("Admin").role(UserRole.ADMIN).build();
        Vehicle vehicle = Vehicle.builder().make("Hyundai").model("Creta").registrationNo("GJ05AB1234").build();
        policy = Policy.builder().id(UUID.randomUUID()).user(owner).vehicle(vehicle).policyNumber("POL-1").status(PolicyStatus.ACTIVE).build();
        claim = Claim.builder().id(UUID.randomUUID()).claimNumber("CLM-1").policy(policy).accidentDate(LocalDate.now().minusDays(3))
                .filedDate(LocalDate.now()).status("Filed").estimatedAmount(37500).build();
        lenient().when(claimMapper.toResponse(any(Claim.class))).thenReturn(new ClaimResponse());
        lenient().when(claimRepository.save(any(Claim.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(claimRepository.findById(claim.getId())).thenReturn(Optional.of(claim));
    }

    private ClaimCostEntryRequest cost(int amount, String note) {
        ClaimCostEntryRequest r = new ClaimCostEntryRequest();
        r.setAmount(amount);
        r.setNote(note);
        return r;
    }

    private ClaimCreateRequest createRequest(String accidentDate) {
        ClaimCreateRequest r = new ClaimCreateRequest();
        r.setPolicyId(policy.getId().toString());
        r.setAccidentDate(accidentDate);
        r.setLocation("Ahmedabad");
        r.setDescription("Another car hit the front bumper and cracked it badly.");
        return r;
    }

    @Test
    void createClaim_filesItAgainstTheOwnersActivePolicy_withAVehicleSnapshotTimelineAndNotification() {
        when(policyRepository.findByIdAndUserId(policy.getId(), owner.getId())).thenReturn(Optional.of(policy));
        when(claimRepository.existsByClaimNumberIgnoreCase(anyString())).thenReturn(false);
        when(claimRepository.save(any(Claim.class))).thenAnswer(i -> {
            Claim c = i.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return c;
        });

        service.createClaim(owner, createRequest(LocalDate.now().minusDays(2).toString()), "1.2.3.4");

        ArgumentCaptor<Claim> saved = ArgumentCaptor.forClass(Claim.class);
        verify(claimRepository).save(saved.capture());
        assertEquals("Filed", saved.getValue().getStatus());
        assertEquals("Hyundai", saved.getValue().getVehicleMake());
        assertEquals("GJ05AB1234", saved.getValue().getRegistrationNo());
        assertTrue(saved.getValue().getClaimNumber().startsWith("CLM-"));
        verify(timelineRepository).save(any(ClaimTimelineEvent.class));
        verify(notificationService).notify(eq(owner), eq("claim"), eq("Claim Filed"), anyString(), anyString());
    }

    @Test
    void createClaim_rejectsAPolicyThatIsNotActive() {
        policy.setStatus(PolicyStatus.EXPIRED);
        when(policyRepository.findByIdAndUserId(policy.getId(), owner.getId())).thenReturn(Optional.of(policy));
        assertThrows(BadRequestException.class, () -> service.createClaim(owner, createRequest(LocalDate.now().toString()), null));
        verify(claimRepository, never()).save(any());
    }

    @Test
    void createClaim_rejectsAFutureAccidentDate() {
        when(policyRepository.findByIdAndUserId(policy.getId(), owner.getId())).thenReturn(Optional.of(policy));
        assertThrows(BadRequestException.class, () -> service.createClaim(owner, createRequest(LocalDate.now().plusDays(2).toString()), null));
    }

    @Test
    void createClaim_rejectsAnotherUsersPolicy() {
        when(policyRepository.findByIdAndUserId(policy.getId(), stranger.getId())).thenReturn(Optional.empty());
        ClaimCreateRequest r = createRequest(LocalDate.now().toString());
        assertThrows(BadRequestException.class, () -> service.createClaim(stranger, r, null));
    }

    @Test
    void anotherUsersClaimCannotBeSeen() {
        assertThrows(ForbiddenException.class, () -> service.getClaimById(claim.getId(), stranger));
    }

    @Test
    void garageQuotation_isStoredBesideTheAiEstimate_withATimelineNote_andTriggersARecalculation() {
        service.setGarageQuotation(claim.getId(), owner, cost(31000, "ABC Motors"), "1.2.3.4");

        assertEquals(31000, claim.getGarageQuotationAmount());
        assertEquals("ABC Motors", claim.getGarageQuotationNote());
        assertEquals(37500, claim.getEstimatedAmount(), "the AI estimate must not be overwritten");
        assertNull(claim.getSurveyorApprovedAmount());

        ArgumentCaptor<ClaimTimelineEvent> ev = ArgumentCaptor.forClass(ClaimTimelineEvent.class);
        verify(timelineRepository).save(ev.capture());
        assertTrue(ev.getValue().getNote().contains("31000"));
        assertTrue(ev.getValue().getNote().contains("ABC Motors"));
        verify(claimAssessmentService).recalculateCosts(claim);
    }

    @Test
    void garageQuotation_cannotBeSetOnSomeoneElsesClaim() {
        assertThrows(ForbiddenException.class, () -> service.setGarageQuotation(claim.getId(), stranger, cost(1000, null), null));
        assertNull(claim.getGarageQuotationAmount());
    }

    @Test
    void surveyorApprovedCost_isAdminOnly_evenForTheClaimOwner() {
        assertThrows(ForbiddenException.class, () -> service.setSurveyorApprovedAmount(claim.getId(), owner, cost(33000, null), null));
        assertNull(claim.getSurveyorApprovedAmount());
    }

    @Test
    void surveyorApprovedCost_isStoredSeparately_whenAnAdminSetsIt() {
        claim.setGarageQuotationAmount(31000);
        service.setSurveyorApprovedAmount(claim.getId(), admin, cost(33000, "Inspected"), null);

        assertEquals(33000, claim.getSurveyorApprovedAmount());
        assertEquals("Inspected", claim.getSurveyorApprovedNote());
        assertEquals(31000, claim.getGarageQuotationAmount());
        assertEquals(37500, claim.getEstimatedAmount());
        verify(claimAssessmentService).recalculateCosts(claim);
    }

    @Test
    void statusChange_isRecordedAsFeedback_inTheTimeline_andTheClaimantIsNotified() {
        ClaimStatusUpdateRequest r = new ClaimStatusUpdateRequest();
        r.setStatus("Rejected");
        service.updateStatus(claim.getId(), admin, r, "1.2.3.4");

        assertEquals("Rejected", claim.getStatus());
        verify(aiFeedbackService).recordDecision(claim, admin, "Rejected");
        verify(timelineRepository).save(any(ClaimTimelineEvent.class));
        verify(notificationService).notify(eq(owner), eq("claim"), eq("Claim Rejected"), anyString(), anyString());
    }

    @Test
    void statusChange_onSomeoneElsesClaim_isRefused() {
        ClaimStatusUpdateRequest r = new ClaimStatusUpdateRequest();
        r.setStatus("Approved");
        assertThrows(ForbiddenException.class, () -> service.updateStatus(claim.getId(), stranger, r, null));
        assertEquals("Filed", claim.getStatus());
    }

    @Test
    void actualAmount_canOnlyBeRecordedOnceTheClaimIsApproved_andOnlyOnce() {
        ClaimActualAmountRequest r = new ClaimActualAmountRequest();
        r.setActualAmount(34500);
        assertThrows(BadRequestException.class, () -> service.updateActualAmount(claim.getId(), owner, r, null));

        claim.setStatus("Approved");
        service.updateActualAmount(claim.getId(), owner, r, null);
        assertEquals(34500, claim.getActualAmount());

        assertThrows(BadRequestException.class, () -> service.updateActualAmount(claim.getId(), owner, r, null));
    }

    @Test
    void closeCase_needsAnApprovedClaimWithTheSettledAmountRecorded() {
        assertThrows(BadRequestException.class, () -> service.closeCase(claim.getId(), owner, null));
        claim.setStatus("Approved");
        assertThrows(BadRequestException.class, () -> service.closeCase(claim.getId(), owner, null));
        claim.setActualAmount(34500);
        service.closeCase(claim.getId(), owner, null);
        assertEquals("Closed", claim.getStatus());
    }
}
