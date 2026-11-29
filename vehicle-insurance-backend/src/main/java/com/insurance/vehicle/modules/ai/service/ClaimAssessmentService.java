package com.insurance.vehicle.modules.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessmentEngine;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessmentEngine.Input;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessmentEngine.PaymentFact;
import com.insurance.vehicle.modules.ai.dto.ClaimAiAssessmentResult;
import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.ai.entity.ClaimAssessmentRecord;
import com.insurance.vehicle.modules.ai.entity.PolicyAiAnalysis;
import com.insurance.vehicle.modules.ai.repository.ClaimAssessmentRepository;
import com.insurance.vehicle.modules.ai.repository.PolicyAiAnalysisRepository;
import com.insurance.vehicle.modules.ai.service.OpenAiDamageVisionClient.VisionAnalysisResponse;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.payment.repository.PaymentScheduleRepository;
import com.insurance.vehicle.modules.policy.entity.Policy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class ClaimAssessmentService {
    private static final Logger log = LoggerFactory.getLogger(ClaimAssessmentService.class);

    private final ClaimAssessmentRepository repository;
    private final PolicyAiAnalysisRepository policyAiAnalysisRepository;
    private final PaymentScheduleRepository paymentScheduleRepository;
    private final ClaimAssessmentEngine engine;
    private final AiKeyConfigService keyConfig;
    private final ObjectMapper objectMapper;

    public ClaimAssessmentService(ClaimAssessmentRepository repository,
                                  PolicyAiAnalysisRepository policyAiAnalysisRepository,
                                  PaymentScheduleRepository paymentScheduleRepository,
                                  ClaimAssessmentEngine engine,
                                  AiKeyConfigService keyConfig,
                                  ObjectMapper objectMapper) {
        this.repository = repository;
        this.policyAiAnalysisRepository = policyAiAnalysisRepository;
        this.paymentScheduleRepository = paymentScheduleRepository;
        this.engine = engine;
        this.keyConfig = keyConfig;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PolicyExtractionResult latestPolicyTerms(Policy policy) {
        PolicyAiAnalysis a = policyAiAnalysisRepository.findFirstByPolicyIdOrderByCreatedAtDesc(policy.getId()).orElse(null);
        if (a == null || !"COMPLETED".equals(a.getStatus()) || a.getRawStructuredResult() == null || a.getRawStructuredResult().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(a.getRawStructuredResult(), PolicyExtractionResult.class);
        } catch (Exception e) {
            log.warn("Could not read saved policy terms for policy {}: {}", policy.getId(), e.getMessage());
            return null;
        }
    }

    @Transactional(readOnly = true)
    public String paymentSummary(Policy policy) {
        return paymentScheduleRepository.findAllByPolicyId(policy.getId()).stream()
                .map(s -> "#" + s.getInstallmentNumber() + " amount " + s.getAmount() + " due " + s.getDueDate()
                        + ("Paid".equalsIgnoreCase(s.getStatus()) ? " paid " + s.getPaidDate() : " unpaid"))
                .reduce((a, b) -> a + "; " + b)
                .orElse(null);
    }

    @Transactional
    public ClaimAssessment assess(Claim claim, ClaimAiAssessmentResult ai, VisionAnalysisResponse vision, boolean local, PolicyExtractionResult terms) {
        Input in = buildInput(claim, local ? "local" : "api", ai, vision, terms);
        ClaimAssessment result = engine.assess(in);
        save(claim, result);
        return result;
    }

    @Transactional(readOnly = true)
    public Optional<ClaimAssessment> find(java.util.UUID claimId) {
        return repository.findByClaimId(claimId).map(r -> read(r.getAssessmentJson()));
    }

    @Transactional
    public ClaimAssessment recalculateCosts(Claim claim) {
        ClaimAssessmentRecord rec = repository.findByClaimId(claim.getId()).orElse(null);
        if (rec == null) return null;
        ClaimAssessment existing = read(rec.getAssessmentJson());
        Input in = buildInput(claim, existing.getMode(), null, null, latestPolicyTerms(claim.getPolicy()));
        ClaimAssessment updated = engine.recalculateCosts(existing, in);
        save(claim, updated);
        return updated;
    }

    @Transactional
    public ClaimAssessment setDamageVerification(Claim claim, int index, String status) {
        if (!List.of("HUMAN_VERIFIED", "UNCLEAR", "AI_DETECTED").contains(status)) {
            throw new BadRequestException("Verification must be HUMAN_VERIFIED, UNCLEAR or AI_DETECTED.");
        }
        ClaimAssessmentRecord rec = repository.findByClaimId(claim.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This claim has not been assessed yet"));
        ClaimAssessment a = read(rec.getAssessmentJson());
        if (index < 0 || index >= a.getDamageItems().size()) {
            throw new BadRequestException("No such damage item.");
        }
        a.getDamageItems().get(index).setVerification(status);
        save(claim, a);
        return a;
    }

    private Input buildInput(Claim claim, String mode, ClaimAiAssessmentResult ai, VisionAnalysisResponse vision, PolicyExtractionResult terms) {
        Policy p = claim.getPolicy();
        var v = p.getVehicle();
        List<PaymentFact> payments = paymentScheduleRepository.findAllByPolicyId(p.getId()).stream()
                .map(s -> new PaymentFact(s.getInstallmentNumber(), s.getAmount(), s.getDueDate(), s.getPaidDate(), s.getStatus()))
                .toList();
        return Input.builder()
                .claimId(claim.getId()).mode(mode).aiSourceLabel(keyConfig.getModel())
                .accidentDate(claim.getAccidentDate()).description(claim.getDescription())
                .claimRegistration(claim.getRegistrationNo()).claimMake(claim.getVehicleMake()).claimModel(claim.getVehicleModel())
                .photoCount(claim.getPhotos() == null ? 0 : claim.getPhotos().size())
                .documentCount(claim.getDocuments() == null ? 0 : claim.getDocuments().size())
                .policyNumber(p.getPolicyNumber()).policyStart(p.getStartDate()).policyEnd(p.getEndDate())
                .policyStatus(p.getStatus() == null ? null : p.getStatus().name()).coverageType(p.getCoverageType())
                .holderName(p.getUser() == null ? null : p.getUser().getName())
                .vehicleRegistration(v == null ? null : v.getRegistrationNo()).vehicleMake(v == null ? null : v.getMake())
                .vehicleModel(v == null ? null : v.getModel()).vehicleYear(v == null ? null : v.getYear())
                .vehicleType(v == null ? null : v.getVehicleType())
                .documentTerms(terms).ai(ai).vision(vision).payments(payments)
                .garageQuotation(claim.getGarageQuotationAmount()).garageQuotationNote(claim.getGarageQuotationNote())
                .surveyorApproved(claim.getSurveyorApprovedAmount()).surveyorApprovedNote(claim.getSurveyorApprovedNote())
                .today(LocalDate.now())
                .build();
    }

    private void save(Claim claim, ClaimAssessment a) {
        try {
            ClaimAssessmentRecord rec = repository.findByClaimId(claim.getId())
                    .orElseGet(() -> ClaimAssessmentRecord.builder().claimId(claim.getId()).build());
            rec.setMode(a.getMode());
            rec.setEligibility(a.getEligibility());
            rec.setMatchScore(a.getEligibilityMatchScore());
            rec.setAssessmentJson(objectMapper.writeValueAsString(a));
            repository.save(rec);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Could not save the claim assessment", e);
        }
    }

    private ClaimAssessment read(String json) {
        try {
            return objectMapper.readValue(json, ClaimAssessment.class);
        } catch (Exception e) {
            throw new IllegalStateException("Saved claim assessment could not be read", e);
        }
    }
}
