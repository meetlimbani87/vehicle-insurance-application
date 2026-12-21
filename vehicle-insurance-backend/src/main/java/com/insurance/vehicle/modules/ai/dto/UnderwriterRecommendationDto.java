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
public class UnderwriterRecommendationDto {
    private String riskLevel;
    private Integer fraudScore;
    private String approvalRecommendation;
    private Boolean fastTrackEligible;
    private String reasoningSummary;

    @Builder.Default
    private List<String> verifiedChecklist = new ArrayList<>();

    @Builder.Default
    private List<String> riskFactors = new ArrayList<>();
}
