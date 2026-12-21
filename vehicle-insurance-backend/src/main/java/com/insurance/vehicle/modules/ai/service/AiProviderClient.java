package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;

public interface AiProviderClient {
    PolicyExtractionResult extractPolicyInformation(String documentText);

    String getProviderName();
}
