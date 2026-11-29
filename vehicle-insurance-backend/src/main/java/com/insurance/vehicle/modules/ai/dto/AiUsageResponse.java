package com.insurance.vehicle.modules.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class AiUsageResponse {
    private boolean configured;
    private String provider;
    private String model;
    private long monthlyTokenBudget;
    private long tokensUsedThisMonth;
    private long tokensRemaining;
    private double percentUsed;
    private long promptTokensThisMonth;
    private long completionTokensThisMonth;
    private long requestsThisMonth;
    private long failedRequestsThisMonth;
    private long avgTokensPerRequest;
    private Double successRate;
    private Long avgLatencyMs;
    private Long estimatedCallsLeft;
    private LocalDate quotaRenews;
    private List<FeatureUsage> byFeature;
    private RateLimit rateLimit;
    private List<RecentCall> recentCalls;

    public record FeatureUsage(String feature, long calls, long tokens) {}

    public record RateLimit(Integer limitRequests, Integer remainingRequests, Integer limitTokens,
                            Integer remainingTokens, String resetRequests, String resetTokens,
                            LocalDateTime capturedAt) {}

    public record RecentCall(LocalDateTime at, String feature, String model, int totalTokens,
                             boolean success, String error, Integer durationMs) {}
}
