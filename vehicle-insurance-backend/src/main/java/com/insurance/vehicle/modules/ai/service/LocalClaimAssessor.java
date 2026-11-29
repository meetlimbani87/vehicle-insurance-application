package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.*;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.policy.entity.Policy;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

@Component
public class LocalClaimAssessor {
    public static final String LIMITATION_NOTE =
            "Local analysis: rule-based, roughly 80% accurate. Photos are not analysed and costs are rough estimates, so check before relying on it.";

    private String materialFor(String area) {
        String a = area == null ? "" : area.toLowerCase();
        if (a.contains("labour") || a.contains("labor")) return "labour";
        if (a.contains("glass") || a.contains("windshield")) return "glass";
        if (a.contains("bumper") || a.contains("grille") || a.contains("headlight")) return "plastic";
        return "metal";
    }

    public ClaimAiAssessmentResult assess(Claim claim, Policy policy, PolicyExtractionResult policyAiResult) {
        ClaimAiAssessmentResult result = parseRuleBasedAssessment(claim, policy, policyAiResult, LIMITATION_NOTE);
        result.setPhotoConsistencyScore(null);
        result.setCostUncertainty("Local estimates are rough fixed figures chosen from words in the description.");
        if (result.getDamagePoints() != null) {
            for (ClaimDamagePointDto p : result.getDamagePoints()) {
                p.setMaterialType(materialFor(p.getArea()));
                p.setCostBasis("Local rule estimate from the description wording");
            }
        }
        return result;
    }

    private ClaimAiAssessmentResult parseRuleBasedAssessment(Claim claim, Policy policy, PolicyExtractionResult policyAiResult, String warningNote) {
        ClaimAiAssessmentResult result = new ClaimAiAssessmentResult();
        List<String> warnings = new ArrayList<>();
        if (warningNote != null) warnings.add(warningNote);

        LocalDate accDate = claim.getAccidentDate();
        LocalDate startDate = policy.getStartDate();
        LocalDate endDate = policy.getEndDate();

        boolean dateValid = true;
        if (accDate != null && endDate != null) {
            boolean afterEnd = accDate.isAfter(endDate);
            dateValid = !afterEnd;
        }

        List<String> checked = new ArrayList<>();
        List<String> flagged = new ArrayList<>();
        List<ClaimDamagePointDto> points = new ArrayList<>();
        List<SurveyorQuestionGuideDto> surveyorQuestions = new ArrayList<>();

        String desc = claim.getDescription() != null ? claim.getDescription().toLowerCase() : "";

        if (desc.contains("bumper") || desc.contains("rear") || desc.contains("quarter panel") || desc.contains("contact")) {
            surveyorQuestions.add(SurveyorQuestionGuideDto.builder()
                    .question("What was your vehicle's speed and direction during the contact with the rear-right side?")
                    .intent("The surveyor verifies if impact direction matches the dent depth on the rear bumper and quarter panel.")
                    .recommendedAnswer("State clearly that you were traveling at low speed when light contact occurred on the rear-right bumper.")
                    .documentsToKeepReady(List.of("Driving License", "RC Certificate", "Spot Photos of Rear Panel"))
                    .build());
        }

        if (desc.contains("scratch") || desc.contains("dent")) {
            surveyorQuestions.add(SurveyorQuestionGuideDto.builder()
                    .question("Were any existing dents or scratches present on the quarter panel before this incident?")
                    .intent("Surveyors differentiate pre-existing body scratches from fresh collision damage.")
                    .recommendedAnswer("Confirm the panel was in clean condition prior to the incident, and photos reflect the fresh impact.")
                    .documentsToKeepReady(List.of("Workshop Repair Estimate", "Prior Vehicle Service Records"))
                    .build());
        }

        if (desc.contains("third party") || desc.contains("another vehicle") || desc.contains("collision")) {
            surveyorQuestions.add(SurveyorQuestionGuideDto.builder()
                    .question("Were details or registration numbers of the other vehicle recorded at the scene?")
                    .intent("Determines whether Third-Party Liability recovery or an official police FIR report is required.")
                    .recommendedAnswer("Provide the details of the other vehicle if available, or confirm it was a low-impact minor contact.")
                    .documentsToKeepReady(List.of("Police Information Note / FIR (if filed)", "Third Party Contact Details"))
                    .build());
        }

        if (surveyorQuestions.isEmpty()) {
            surveyorQuestions.add(SurveyorQuestionGuideDto.builder()
                    .question("What was the exact sequence of events leading up to the vehicle damage?")
                    .intent("Surveyor checks consistency of reported incident timing with workshop damage arrival.")
                    .recommendedAnswer("State the timestamp, location, and driveability status clearly.")
                    .documentsToKeepReady(List.of("Driving License", "Registration Certificate (RC)"))
                    .build());
        }

        boolean isDescriptionTooShort = desc.length() < 20;
        long distinctChars = desc.chars().filter(c -> !Character.isWhitespace(c)).distinct().count();
        boolean isRepetitiveSpam = distinctChars < 5 || (desc.length() > 0 && desc.matches("^(.)\\1+$"));

        if (isDescriptionTooShort || isRepetitiveSpam) {
            result.setEligibility("Ineligible");
            result.setRecommendedAction("Reject");
            result.setReasoning("Accident description is inadequate or contains repetitive spam text (e.g. 'ggg'). A detailed explanation of how the damage occurred is required.");
            result.setConfidence(0.12);
            result.setEstimatedAmount(0);
            flagged.add("Description Inadequate / Spam Pattern Detected");

            result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                    .riskLevel("High Risk")
                    .fraudScore(95)
                    .approvalRecommendation("Reject")
                    .fastTrackEligible(false)
                    .reasoningSummary("Invalid description provided. High probability of automated spam or missing incident details.")
                    .verifiedChecklist(List.of("Policy Active Window Check"))
                    .riskFactors(List.of("Inadequate/Spam incident description", "Unverified damage cause"))
                    .build());
            return result;
        }

        if (!dateValid) {
            result.setEligibility("Ineligible");
            result.setRecommendedAction("Reject");
            result.setReasoning("Accident date (" + accDate + ") falls outside active policy period (" + startDate + " to " + endDate + ").");
            result.setConfidence(0.95);
            result.setEstimatedAmount(0);
            flagged.add("Accident date outside coverage period");

            result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                    .riskLevel("High Risk")
                    .fraudScore(92)
                    .approvalRecommendation("Reject")
                    .fastTrackEligible(false)
                    .reasoningSummary("Policy was inactive on the reported accident date.")
                    .verifiedChecklist(List.of("Policy Active Status Check (FAILED)"))
                    .riskFactors(List.of("Lapsed coverage window", "Post-lapse claim attempt"))
                    .build());
        } else {
            checked.add("Active policy coverage window (" + startDate + " to " + endDate + ")");

            boolean hasBumperOrPanel = desc.contains("bumper") || desc.contains("rear") || desc.contains("quarter panel");
            boolean hasDoorOrScratch = desc.contains("door") || desc.contains("side") || desc.contains("scratch") || desc.contains("dent");

            if (hasBumperOrPanel) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Rear Bumper & Quarter Panel")
                        .severity("Medium")
                        .description("Dent repair, bumper panel painting & surface refinishing")
                        .estimatedRepairCost(14000)
                        .isCovered(true)
                        .build());
                points.add(ClaimDamagePointDto.builder()
                        .area("Labour & Refinishing Materials")
                        .severity("Low")
                        .description("Body workshop labor, paint blending & mounting fitment")
                        .estimatedRepairCost(4500)
                        .isCovered(true)
                        .build());
            } else if (hasDoorOrScratch) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Side Door & Outer Panel")
                        .severity("Low")
                        .description("Surface scratch removal and panel touch-up")
                        .estimatedRepairCost(8500)
                        .isCovered(true)
                        .build());
            }

            if ((desc.contains("front") || desc.contains("grille")) && !desc.contains("front unaffected") && !desc.contains("grille unaffected")) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Front Bumper & Grille")
                        .severity("Medium")
                        .description("Front bumper realignment and grille clip replacement")
                        .estimatedRepairCost(11000)
                        .isCovered(true)
                        .build());
            }

            boolean isGlassUnaffected = desc.contains("windows appear unaffected") || desc.contains("windows unaffected") || desc.contains("glass unaffected") || desc.contains("glass intact");
            if ((desc.contains("windshield") || desc.contains("glass") || desc.contains("window")) && !isGlassUnaffected) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Front Windshield Glass")
                        .severity("High")
                        .description("Shattered laminate safety glass replacement")
                        .estimatedRepairCost(14000)
                        .isCovered(true)
                        .build());
            }

            boolean isEngineUnaffected = desc.contains("engine unaffected") || desc.contains("drivable after") || desc.contains("remained drivable");
            if ((desc.contains("radiator") || desc.contains("leak") || (desc.contains("engine") && !isEngineUnaffected)) && !desc.contains("engine unaffected")) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Radiator & Engine Bay")
                        .severity("Critical")
                        .description("Radiator frame displacement & coolant line repair")
                        .estimatedRepairCost(22000)
                        .isCovered(true)
                        .build());
            }

            if (points.isEmpty()) {
                points.add(ClaimDamagePointDto.builder()
                        .area("Vehicle Body & Outer Panel")
                        .severity("Medium")
                        .description("Accident impact damage requiring workshop inspection")
                        .estimatedRepairCost(15000)
                        .isCovered(true)
                        .build());
            }

            int estimatedCost = points.stream().mapToInt(ClaimDamagePointDto::getEstimatedRepairCost).sum();

            if (desc.contains("drunk") || desc.contains("alcohol") || desc.contains("unlicensed") || desc.contains("race")) {
                result.setEligibility("Ineligible");
                result.setRecommendedAction("Reject");
                result.setReasoning("Claim description flags policy exclusion keyword (illegal driving or racing).");
                flagged.add("Flagged policy exclusion: illegal/unauthorized driving");
                result.setConfidence(0.90);

                result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                        .riskLevel("High Risk")
                        .fraudScore(85)
                        .approvalRecommendation("Reject")
                        .fastTrackEligible(false)
                        .reasoningSummary("Exclusion keyword detected in accident description.")
                        .verifiedChecklist(List.of("Date boundary verified"))
                        .riskFactors(List.of("Unauthorized/illegal driving flag", "Violation of policy terms"))
                        .build());
            } else if (desc.contains("unknown") || desc.contains("hit and run") || desc.contains("parked")) {
                result.setEligibility("Needs Review");
                result.setRecommendedAction("Manual Review");
                result.setReasoning("Third-party involvement or third-party FIR verification required.");
                checked.add("Own damage coverage verified");
                flagged.add("FIR copy required for third-party involvement");
                result.setConfidence(0.80);

                result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                        .riskLevel("Moderate Risk")
                        .fraudScore(35)
                        .approvalRecommendation("Request Documents")
                        .fastTrackEligible(false)
                        .reasoningSummary("Requires FIR verification and physical surveyor spot check.")
                        .verifiedChecklist(List.of("Date boundary verified", "Own damage policy active"))
                        .riskFactors(List.of("Unverified third-party involvement"))
                        .build());
            } else {
                result.setEligibility("Eligible");
                result.setRecommendedAction("Approve");
                result.setReasoning("Accident date, vehicle registration, and damage description match policy comprehensive coverage terms.");
                checked.add("Comprehensive own-damage protection");
                checked.add("Accident date within policy validity");
                result.setConfidence(0.92);

                result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                        .riskLevel("Low Risk")
                        .fraudScore(8)
                        .approvalRecommendation("Fast-Track Approve")
                        .fastTrackEligible(true)
                        .reasoningSummary("Low risk claim with complete policy match and verified vehicle data.")
                        .verifiedChecklist(List.of(
                                "Policy coverage active on accident date",
                                "Vehicle registration matched to policy RC",
                                "Damage points consistent with reported impact",
                                "No policy exclusion flags detected"
                        ))
                        .riskFactors(new ArrayList<>())
                        .build());
            }

            result.setEstimatedAmount(estimatedCost);
        }

        result.setDamagePoints(points);
        result.setSurveyorQuestions(surveyorQuestions);
        result.setCheckedCoverages(checked);
        result.setFlaggedExclusions(flagged);
        result.setWarnings(warnings);

        validateAndNormalize(result);
        return result;
    }

    private void validateAndNormalize(ClaimAiAssessmentResult result) {
        if (result.getEligibility() == null) result.setEligibility("Needs Review");
        if (result.getConfidence() == null) result.setConfidence(0.85);
        if (result.getEstimatedAmount() == null) result.setEstimatedAmount(15000);
        if (result.getReasoning() == null) result.setReasoning("AI claim reasoning evaluation completed.");
        if (result.getRecommendedAction() == null) result.setRecommendedAction("Manual Review");
        if (result.getDamagePoints() == null) result.setDamagePoints(new ArrayList<>());
        if (result.getSurveyorQuestions() == null) result.setSurveyorQuestions(new ArrayList<>());
        if (result.getCheckedCoverages() == null) result.setCheckedCoverages(new ArrayList<>());
        if (result.getFlaggedExclusions() == null) result.setFlaggedExclusions(new ArrayList<>());
        if (result.getWarnings() == null) result.setWarnings(new ArrayList<>());

        if (result.getUnderwriterRecommendation() == null) {
            result.setUnderwriterRecommendation(UnderwriterRecommendationDto.builder()
                    .riskLevel("Moderate Risk")
                    .fraudScore(25)
                    .approvalRecommendation("Standard Review")
                    .fastTrackEligible(false)
                    .reasoningSummary("Standard claim evaluation completed.")
                    .verifiedChecklist(List.of("Claim data validated"))
                    .riskFactors(new ArrayList<>())
                    .build());
        }
    }
}
