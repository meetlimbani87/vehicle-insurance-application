package com.insurance.vehicle.modules.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.modules.ai.dto.*;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.policy.entity.Policy;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class OpenAiClaimAssessmentClient {
    private static final String SYSTEM_PROMPT = """
        You are an assistant to a human motor-insurance surveyor. You examine one vehicle insurance claim against its policy.

        Rules:
        - The system checks the accident date against the policy period itself. Do not decide eligibility from dates alone; if the
          description and the claim data disagree, say so in descriptionReview.concerns.
        - Never invent workshop quotations or exact prices. Give indicative market-range estimates, with a low and high figure and a
          short basis for each component, and say how uncertain the total is in costUncertainty.
        - List each repair item separately (parts, then labour and painting as their own items) with its material type.
        - Set isCovered to false only when the policy terms given below exclude that item, and give the exclusionReason.
        - Do not approve or reject the claim. recommendedAction is only a suggestion for the surveyor.
        - Independently re-check every area listed under crossChecks from the raw data given, without assuming anything is fine.
          Dates written with slashes are day/month/year. For each area answer OK, PROBLEM or UNSURE with a one-sentence reason.
          Areas, use exactly these ids:
            description: is it a real, readable account of an accident (not keyboard mashing, numbers only or repeated text)?
            accident_date: do the date in the description and the claim's accident date agree?
            policy_period: is the accident date inside the policy start and end dates (both days included) and is the policy in force?
            vehicle_identity: do the registration, make and model agree across the claim, the description and the policy?
            payments: was any instalment due on or before the accident date still unpaid at that time?
            cost_estimate: are your repair costs plausible, and do they add up to estimatedAmount?

        Return ONLY a JSON object matching this exact JSON schema:
        {
          "eligibility": "Eligible / Needs Review / Ineligible",
          "confidence": 0.0 to 1.0,
          "estimatedAmount": integer (the sum of the estimatedRepairCost values below),
          "costUncertainty": "string: how reliable the estimate is and why",
          "reasoning": "string explanation",
          "recommendedAction": "Approve / Manual Review / Reject",
          "descriptionReview": {
            "consistent": true or false,
            "concerns": ["string: anything in the description that conflicts with the claim, policy or itself"]
          },
          "crossChecks": [
            {
              "area": "description / accident_date / policy_period / vehicle_identity / payments / cost_estimate",
              "verdict": "OK / PROBLEM / UNSURE",
              "reason": "one sentence"
            }
          ],
          "damagePoints": [
            {
              "area": "string, e.g. Front bumper replacement",
              "severity": "Low / Medium / High / Critical",
              "description": "string",
              "estimatedRepairCost": integer,
              "costLow": integer,
              "costHigh": integer,
              "costBasis": "string: how this figure was estimated",
              "materialType": "metal / plastic / fibre / glass / rubber / labour / paint / other",
              "isCovered": true or false,
              "exclusionReason": "string or null"
            }
          ],
          "surveyorQuestions": [
            {
              "question": "string surveyor question",
              "intent": "string explanation of why surveyor asks this",
              "recommendedAnswer": "string guidance on how the claimant should answer accurately",
              "documentsToKeepReady": ["string document name"]
            }
          ],
          "underwriterRecommendation": {
            "riskLevel": "Low Risk / Moderate Risk / High Risk",
            "fraudScore": integer 0 to 100,
            "approvalRecommendation": "Fast-Track Approve / Standard Review / Request Documents / Reject",
            "fastTrackEligible": true or false,
            "reasoningSummary": "string summary",
            "verifiedChecklist": ["string"],
            "riskFactors": ["string"]
          },
          "checkedCoverages": ["string"],
          "flaggedExclusions": ["string"],
          "warnings": ["string"]
        }
        """;

    private final ObjectMapper objectMapper;
    private final OpenAiHttpClient openAi;

    public OpenAiClaimAssessmentClient(ObjectMapper objectMapper, OpenAiHttpClient openAi) {
        this.objectMapper = objectMapper;
        this.openAi = openAi;
    }

    public ClaimAiAssessmentResult assessClaim(Claim claim, Policy policy, PolicyExtractionResult policyAiResult, String feedbackContext, String paymentSummary) {
        StringBuilder promptText = new StringBuilder();
        promptText.append("CLAIM DETAILS:\n");
        promptText.append("Claim Number: ").append(claim.getClaimNumber()).append("\n");
        promptText.append("Accident Date: ").append(claim.getAccidentDate()).append("\n");
        promptText.append("Filed Date: ").append(claim.getFiledDate()).append("\n");
        promptText.append("Location: ").append(claim.getLocation()).append("\n");
        promptText.append("Description: ").append(claim.getDescription()).append("\n");
        promptText.append("Vehicle: ").append(claim.getVehicleMake()).append(" ").append(claim.getVehicleModel()).append(" (").append(claim.getRegistrationNo()).append(")\n\n");

        promptText.append("POLICY DETAILS:\n");
        promptText.append("Policy Number: ").append(policy.getPolicyNumber()).append("\n");
        promptText.append("Provider: ").append(policy.getInsuranceCompany()).append("\n");
        promptText.append("Coverage Type: ").append(policy.getCoverageType()).append("\n");
        promptText.append("Start Date: ").append(policy.getStartDate()).append("\n");
        promptText.append("End Date: ").append(policy.getEndDate()).append("\n");
        promptText.append("Policy Status: ").append(policy.getStatus()).append("\n");
        if (policy.getVehicle() != null) {
            promptText.append("Registered vehicle on the policy: ").append(policy.getVehicle().getMake()).append(" ")
                    .append(policy.getVehicle().getModel()).append(" (").append(policy.getVehicle().getRegistrationNo()).append(")\n");
        }
        promptText.append("Premium Amount: ₹").append(policy.getPremiumAmount()).append("\n");
        if (paymentSummary != null && !paymentSummary.isBlank()) {
            promptText.append("Premium schedule: ").append(paymentSummary).append("\n");
        }
        promptText.append("\n");

        if (policyAiResult != null) {
          promptText.append("SAVED POLICY AI TERMS:\n");
          if (policyAiResult.getIncludedCoverage() != null) {
              promptText.append("Included Coverages: ").append(String.join(", ", policyAiResult.getIncludedCoverage())).append("\n");
          }
          if (policyAiResult.getExclusions() != null) {
              promptText.append("Exclusions: ").append(String.join(", ", policyAiResult.getExclusions())).append("\n");
          }
          if (policyAiResult.getLimits() != null) {
              promptText.append("Limits: ").append(String.join(", ", policyAiResult.getLimits())).append("\n");
          }
        }

        if (policyAiResult != null && policyAiResult.getCoverage() != null) {
            var cov = policyAiResult.getCoverage();
            promptText.append("Policy financial terms read from the policy document: IDV ").append(cov.getInsuredDeclaredValue())
                    .append(", compulsory deductible ").append(cov.getCompulsoryDeductible())
                    .append(", voluntary deductible ").append(cov.getVoluntaryDeductible())
                    .append(", add-ons ").append(cov.getAddOns() == null ? "[]" : String.join(", ", cov.getAddOns())).append("\n");
            if (policyAiResult.getClaimRequirements() != null) {
                promptText.append("Claim requirements: ").append(String.join(", ", policyAiResult.getClaimRequirements())).append("\n");
            }
            promptText.append("\n");
        }

        if (feedbackContext != null && !feedbackContext.isBlank()) {
            promptText.append(feedbackContext);
        }

        List<Map<String, Object>> messages = List.of(
                Map.of("role", "system", "content", SYSTEM_PROMPT),
                Map.of("role", "user", "content", promptText.toString()));

        String rawJson = openAi.chatJson("claim-assessment", messages);
        try {
            ClaimAiAssessmentResult result = objectMapper.readValue(rawJson, ClaimAiAssessmentResult.class);
            normalize(result);
            return result;
        } catch (Exception e) {
            throw new AiProviderException("AI returned a claim assessment that could not be read: " + e.getMessage(), e);
        }
    }

    private void normalize(ClaimAiAssessmentResult result) {
        if (result.getEligibility() == null) result.setEligibility("Needs Review");
        if (result.getRecommendedAction() == null) result.setRecommendedAction("Manual Review");
        if (result.getCrossChecks() == null) result.setCrossChecks(new ArrayList<>());
        if (result.getDamagePoints() == null) result.setDamagePoints(new ArrayList<>());
        if (result.getSurveyorQuestions() == null) result.setSurveyorQuestions(new ArrayList<>());
        if (result.getCheckedCoverages() == null) result.setCheckedCoverages(new ArrayList<>());
        if (result.getFlaggedExclusions() == null) result.setFlaggedExclusions(new ArrayList<>());
        if (result.getWarnings() == null) result.setWarnings(new ArrayList<>());
    }
}
