package com.insurance.vehicle.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClaimAiAssessmentResult {
    private String eligibility;
    private Double confidence;
    private Double approvalProbability;
    private Integer photoConsistencyScore;
    private Integer estimatedAmount;
    private String reasoning;
    private String recommendedAction;
    private String costUncertainty;
    private DescriptionReview descriptionReview;

    @Builder.Default
    private List<CrossCheck> crossChecks = new ArrayList<>();

    @Builder.Default
    private List<ClaimDamagePointDto> damagePoints = new ArrayList<>();

    @Builder.Default
    private List<VisualDamagePointDto> visualDamagePoints = new ArrayList<>();

    private PaymentHealthSummaryDto paymentHealthSummary;

    @Builder.Default
    private List<SurveyorQuestionGuideDto> surveyorQuestions = new ArrayList<>();

    private UnderwriterRecommendationDto underwriterRecommendation;

    @Builder.Default
    private List<String> checkedCoverages = new ArrayList<>();

    @Builder.Default
    private List<String> flaggedExclusions = new ArrayList<>();

    @Builder.Default
    private List<String> warnings = new ArrayList<>();
}
