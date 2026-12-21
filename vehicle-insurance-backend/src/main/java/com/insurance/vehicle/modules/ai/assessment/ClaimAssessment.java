package com.insurance.vehicle.modules.ai.assessment;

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
public class ClaimAssessment {
    public static final String VERIFIED = "Verified";
    public static final String PASSED = "Passed";
    public static final String WARNING = "Warning";
    public static final String FAILED = "Failed";
    public static final String MANUAL_REVIEW = "Requires Manual Review";
    public static final String PENDING = "Pending";

    private String claimId;
    private String mode;
    private String assessedAt;

    private Integer eligibilityMatchScore;
    private Integer uncappedMatchScore;
    private String eligibility;
    private String overallStatus;
    private boolean requiresManualReview;
    private String summary;
    private String disclaimer;

    @Builder.Default private List<String> criticalFailures = new ArrayList<>();
    @Builder.Default private List<String> manualReviewReasons = new ArrayList<>();
    @Builder.Default private List<Category> categories = new ArrayList<>();
    @Builder.Default private List<DamageItem> damageItems = new ArrayList<>();
    private PhotoSummary photos;
    private DescriptionInfo description;
    private PolicyInfo policy;
    private Costs costs;
    @Builder.Default private List<CostComponent> costComponents = new ArrayList<>();
    @Builder.Default private List<Calculation> calculations = new ArrayList<>();
    @Builder.Default private List<String> missingDocuments = new ArrayList<>();
    @Builder.Default private List<String> nextActions = new ArrayList<>();
    @Builder.Default private List<SurveyorQuestion> surveyorQuestions = new ArrayList<>();

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class SurveyorQuestion {
        private String question;
        private String intent;
        private String recommendedAnswer;
        @Builder.Default private List<String> documentsToKeepReady = new ArrayList<>();
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Category {
        private String id;
        private String label;
        private int weightPercent;
        private int score;
        private double contribution;
        private String status;
        private String method;
        private String reason;
        @Builder.Default private List<Check> checks = new ArrayList<>();
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Check {
        private String id;
        private String title;
        private String status;
        private String extractedValue;
        private String policyValue;
        private String message;
        private int weight;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class DamageItem {
        private String component;
        private String location;
        private String damageType;
        private String severity;
        private Integer confidence;
        private String description;
        private String verification;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class PhotoSummary {
        private int photoCount;
        private boolean analysed;
        private Boolean containsVehicle;
        private Boolean imageClear;
        private String detectedMake;
        private String detectedModel;
        private String detectedRegistration;
        private Integer consistencyScore;
        private String note;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class DescriptionInfo {
        private boolean valid;
        private String status;
        @Builder.Default private List<String> issues = new ArrayList<>();
        private String extractedDate;
        private String extractedDateText;
        private boolean dateAmbiguous;
        private String extractedTime;
        private String extractedLocation;
        private String extractedRegistration;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class PolicyInfo {
        private String policyNumber;
        private String startDate;
        private String endDate;
        private String status;
        private String coverageType;
        private Integer idv;
        private Integer compulsoryDeductible;
        private Integer voluntaryDeductible;
        private Boolean zeroDepreciation;
        @Builder.Default private List<String> addOns = new ArrayList<>();
        private String validityStatus;
        private String validityMessage;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Costs {
        private Integer aiEstimate;
        private String aiEstimateSource;
        private String uncertainty;
        private Integer garageQuotation;
        private String garageQuotationNote;
        private Integer surveyorApproved;
        private String surveyorApprovedNote;
        @Builder.Default private List<String> differences = new ArrayList<>();
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class CostComponent {
        private String component;
        private String materialType;
        private Integer estimatedCost;
        private Integer low;
        private Integer high;
        private String basis;
        private Boolean covered;
        private String exclusionReason;
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Calculation {
        private String basis;
        private String label;
        private int grossAmount;
        private int excludedAmount;
        private int depreciationAmount;
        private Integer compulsoryDeductible;
        private Integer voluntaryDeductible;
        private Integer totalDeductible;
        private boolean deductibleComplete;
        private Integer idvCap;
        private int payable;
        private boolean preliminary;
        @Builder.Default private List<Line> lines = new ArrayList<>();
        @Builder.Default private List<String> notes = new ArrayList<>();
    }

    @Data @Builder @NoArgsConstructor @AllArgsConstructor
    public static class Line {
        private String label;
        private Integer amount;
        private String note;
    }
}
