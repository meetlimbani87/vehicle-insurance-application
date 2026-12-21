package com.insurance.vehicle.modules.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.modules.ai.dto.*;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class OpenAiPolicyExtractorClient implements AiProviderClient {
    private static final String SYSTEM_PROMPT = """
        You are an insurance policy document extraction engine.

        Extract only information explicitly supported by the supplied insurance policy document.

        Do not invent missing information.

        When information is absent or ambiguous, return null or an empty list.

        Preserve monetary values accurately.

        Normalize confidently identified dates to YYYY-MM-DD.

        Separate coverage from exclusions.

        Do not decide whether a future insurance claim should be approved.

        Do not provide legal conclusions.

        Return ONLY a JSON object matching this exact JSON schema:
        {
          "policyNumber": "string or null",
          "insuranceCompany": "string or null",
          "policyholderName": "string or null",
          "vehicle": {
            "registrationNo": "string or null",
            "make": "string or null",
            "model": "string or null",
            "year": integer or null,
            "vehicleType": "string or null"
          },
          "coverage": {
            "startDate": "YYYY-MM-DD or null",
            "endDate": "YYYY-MM-DD or null",
            "coverageType": "Comprehensive / Third Party / etc or null",
            "insuredDeclaredValue": "string or null",
            "deductible": "string or null (the total deductible if stated as one figure)",
            "compulsoryDeductible": "string or null (the compulsory/standard excess amount)",
            "voluntaryDeductible": "string or null (the voluntary excess amount)",
            "addOns": ["string: each add-on cover, e.g. Zero Depreciation, Engine Protection, Roadside Assistance"]
          },
          "payment": {
            "totalPremium": "string or null",
            "paymentInterval": "one-time / monthly / quarterly / annually or null",
            "installmentAmount": "string or null",
            "nextPaymentDate": "YYYY-MM-DD or null"
          },
          "includedCoverage": ["string"],
          "exclusions": ["string"],
          "claimRequirements": ["string"],
          "limits": ["string"],
          "specialConditions": ["string"],
          "warnings": ["string"],
          "confidence": 0.0 to 1.0
        }
        """;

    private static final Set<String> VEHICLE_TYPES = Set.of("two-wheeler", "car", "suv", "commercial");

    private final ObjectMapper objectMapper;
    private final OpenAiHttpClient openAi;

    public OpenAiPolicyExtractorClient(ObjectMapper objectMapper, OpenAiHttpClient openAi) {
        this.objectMapper = objectMapper;
        this.openAi = openAi;
    }

    @Override
    public String getProviderName() {
        return openAi.providerLabel();
    }

    @Override
    public PolicyExtractionResult extractPolicyInformation(String documentText) {
        if (documentText == null || documentText.isBlank()) {
            throw new AiProviderException("The uploaded document contains no readable text to analyse.");
        }

        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", "Insurance Document Text:\n" + documentText));

        String rawJson = openAi.chatJson("policy-extraction", messages);
        try {
            PolicyExtractionResult result = objectMapper.readValue(rawJson, PolicyExtractionResult.class);
            normalize(result);
            return result;
        } catch (Exception e) {
            throw new AiProviderException("AI returned a reply that could not be read: " + e.getMessage(), e);
        }
    }

    private void normalize(PolicyExtractionResult result) {
        if (result.getConfidence() == null) result.setConfidence(0.0);
        if (result.getIncludedCoverage() == null) result.setIncludedCoverage(new ArrayList<>());
        if (result.getExclusions() == null) result.setExclusions(new ArrayList<>());
        if (result.getClaimRequirements() == null) result.setClaimRequirements(new ArrayList<>());
        if (result.getLimits() == null) result.setLimits(new ArrayList<>());
        if (result.getSpecialConditions() == null) result.setSpecialConditions(new ArrayList<>());
        if (result.getWarnings() == null) result.setWarnings(new ArrayList<>());

        if (result.getVehicle() == null) result.setVehicle(new ExtractedVehicleDto());
        if (result.getCoverage() == null) result.setCoverage(new ExtractedCoverageDto());
        if (result.getPayment() == null) result.setPayment(new ExtractedPaymentDto());

        if (result.getPolicyNumber() != null) {
            result.setPolicyNumber(clamp(result.getPolicyNumber().trim(), 30));
        }
        if (result.getInsuranceCompany() != null) {
            result.setInsuranceCompany(clamp(result.getInsuranceCompany().trim(), 80));
        }

        ExtractedVehicleDto v = result.getVehicle();
        if (v.getRegistrationNo() != null) {
            v.setRegistrationNo(clamp(v.getRegistrationNo().replaceAll("[^A-Za-z0-9]", "").toUpperCase(), 11));
        }
        if (v.getModel() != null) v.setModel(clamp(v.getModel().trim(), 40));
        if (v.getMake() != null) v.setMake(clamp(v.getMake().trim(), 40));

        if (v.getVehicleType() != null) {
            String t = v.getVehicleType().trim().toLowerCase();
            v.setVehicleType(VEHICLE_TYPES.contains(t) ? t : null);
        }
    }

    private String clamp(String s, int max) {
        return s.length() > max ? s.substring(0, max).trim() : s;
    }
}
