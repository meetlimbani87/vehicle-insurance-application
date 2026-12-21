package com.insurance.vehicle.modules.ai.controller;

import com.insurance.vehicle.modules.ai.dto.PolicyAiAnalysisResponse;
import com.insurance.vehicle.modules.ai.service.AiPolicyAnalysisService;
import com.insurance.vehicle.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/policies")
public class PolicyAiAnalysisController {
    private final AiPolicyAnalysisService aiPolicyAnalysisService;

    public PolicyAiAnalysisController(AiPolicyAnalysisService aiPolicyAnalysisService) {
        this.aiPolicyAnalysisService = aiPolicyAnalysisService;
    }

    @PostMapping("/{policyId}/ai-analysis")
    public ResponseEntity<PolicyAiAnalysisResponse> analyzePolicy(
            @PathVariable UUID policyId,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        String documentUrl = body != null ? body.get("documentUrl") : null;
        String mode = body != null ? body.get("mode") : null;
        PolicyAiAnalysisResponse response = aiPolicyAnalysisService.analyzePolicyDocument(
                policyId, currentUser.getUser(), documentUrl, mode
        );
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{policyId}/ai-analysis")
    public ResponseEntity<PolicyAiAnalysisResponse> getLatestAnalysis(
            @PathVariable UUID policyId,
            @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        PolicyAiAnalysisResponse response = aiPolicyAnalysisService.getLatestAnalysis(
                policyId, currentUser.getUser()
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/extract-preview", consumes = "multipart/form-data")
    public ResponseEntity<com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult> extractPreview(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "mode", required = false) String mode
    ) {
        return ResponseEntity.ok(aiPolicyAnalysisService.extractPreview(file, mode));
    }
}
