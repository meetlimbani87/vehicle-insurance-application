package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.PolicyAiAnalysisResponse;
import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface AiPolicyAnalysisService {
    default PolicyAiAnalysisResponse analyzePolicyDocument(UUID policyId, User currentUser, String documentUrl) {
        return analyzePolicyDocument(policyId, currentUser, documentUrl, null);
    }

    PolicyAiAnalysisResponse analyzePolicyDocument(UUID policyId, User currentUser, String documentUrl, String mode);

    PolicyAiAnalysisResponse getLatestAnalysis(UUID policyId, User currentUser);

    default PolicyExtractionResult extractPreview(MultipartFile file) {
        return extractPreview(file, null);
    }

    PolicyExtractionResult extractPreview(MultipartFile file, String mode);
}
