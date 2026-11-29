package com.insurance.vehicle.modules.claim.controller;

import com.insurance.vehicle.common.enums.UserRole;
import com.insurance.vehicle.common.exception.ForbiddenException;
import com.insurance.vehicle.common.exception.ResourceNotFoundException;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment;
import com.insurance.vehicle.modules.ai.assessment.DescriptionAnalyzer;
import com.insurance.vehicle.modules.ai.service.ClaimAssessmentService;
import com.insurance.vehicle.modules.claim.dto.ClaimCostEntryRequest;
import com.insurance.vehicle.modules.claim.dto.ClaimResponse;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.claim.repository.ClaimRepository;
import com.insurance.vehicle.modules.claim.service.ClaimService;
import com.insurance.vehicle.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/claims")
public class ClaimAssessmentController {
    private final ClaimService claimService;
    private final ClaimAssessmentService assessmentService;
    private final ClaimRepository claimRepository;
    private final DescriptionAnalyzer descriptionAnalyzer;

    public ClaimAssessmentController(ClaimService claimService, ClaimAssessmentService assessmentService,
                                     ClaimRepository claimRepository, DescriptionAnalyzer descriptionAnalyzer) {
        this.claimService = claimService;
        this.assessmentService = assessmentService;
        this.claimRepository = claimRepository;
        this.descriptionAnalyzer = descriptionAnalyzer;
    }

    @GetMapping("/{id}/assessment")
    public ResponseEntity<ClaimAssessment> getAssessment(@PathVariable UUID id, @AuthenticationPrincipal CustomUserDetails currentUser) {
        claimService.getClaimById(id, currentUser.getUser());
        return ResponseEntity.ok(assessmentService.find(id)
                .orElseThrow(() -> new ResourceNotFoundException("This claim has not been assessed yet")));
    }

    @PatchMapping("/{id}/garage-quotation")
    public ResponseEntity<ClaimResponse> setGarageQuotation(@PathVariable UUID id, @Valid @RequestBody ClaimCostEntryRequest body,
                                                            @AuthenticationPrincipal CustomUserDetails currentUser, HttpServletRequest req) {
        return ResponseEntity.ok(claimService.setGarageQuotation(id, currentUser.getUser(), body, req.getRemoteAddr()));
    }

    @PatchMapping("/{id}/surveyor-approved-amount")
    public ResponseEntity<ClaimResponse> setSurveyorApproved(@PathVariable UUID id, @Valid @RequestBody ClaimCostEntryRequest body,
                                                             @AuthenticationPrincipal CustomUserDetails currentUser, HttpServletRequest req) {
        return ResponseEntity.ok(claimService.setSurveyorApprovedAmount(id, currentUser.getUser(), body, req.getRemoteAddr()));
    }

    @PatchMapping("/{id}/assessment/damage-items/{index}/verification")
    public ResponseEntity<ClaimAssessment> verifyDamageItem(@PathVariable UUID id, @PathVariable int index, @RequestBody Map<String, String> body,
                                                            @AuthenticationPrincipal CustomUserDetails currentUser) {
        if (currentUser.getUser().getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("Only an admin can verify damage items");
        }
        Claim claim = claimRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Claim not found"));
        return ResponseEntity.ok(assessmentService.setDamageVerification(claim, index, body.get("status")));
    }

    @PostMapping("/validate-description")
    public ResponseEntity<Map<String, Object>> validateDescription(@RequestBody Map<String, String> body) {
        DescriptionAnalyzer.Result r = descriptionAnalyzer.analyze(body.get("description"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("valid", r.valid);
        out.put("status", r.status);
        out.put("issues", r.issues);
        out.put("extractedDate", r.extractedDate == null ? null : r.extractedDate.toString());
        out.put("dateAmbiguous", r.dateAmbiguous);
        out.put("extractedTime", r.extractedTime);
        out.put("extractedLocation", r.extractedLocation);
        out.put("extractedRegistration", r.extractedRegistration);
        String entered = body.get("accidentDate");
        if (entered != null && !entered.isBlank() && r.extractedDate != null) {
            try {
                out.put("dateMatchesForm", r.extractedDate.equals(LocalDate.parse(entered)));
            } catch (Exception ignored) {
            }
        }
        return ResponseEntity.ok(out);
    }
}
