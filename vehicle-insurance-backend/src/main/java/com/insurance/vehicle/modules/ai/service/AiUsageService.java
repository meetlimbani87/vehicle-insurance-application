package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.AiUsageResponse;
import com.insurance.vehicle.modules.ai.entity.AiUsageLog;
import com.insurance.vehicle.modules.ai.repository.AiUsageLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class AiUsageService {
    private final AiUsageLogRepository repository;
    private final AiKeyConfigService keyConfig;

    @Value("${ai.monthly-token-budget:1000000}")
    private long monthlyTokenBudget;

    public AiUsageService(AiUsageLogRepository repository, AiKeyConfigService keyConfig) {
        this.repository = repository;
        this.keyConfig = keyConfig;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AiUsageLog entry) {
        if (entry.getErrorMessage() != null && entry.getErrorMessage().length() > 500) {
            entry.setErrorMessage(entry.getErrorMessage().substring(0, 500));
        }
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public AiUsageResponse getUsage() {
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        List<AiUsageLog> month = repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(monthStart);

        long used = 0, prompt = 0, completion = 0, ok = 0, failed = 0, durationSum = 0, durationCount = 0;
        Map<String, long[]> byFeature = new TreeMap<>();
        for (AiUsageLog l : month) {
            used += l.getTotalTokens();
            prompt += l.getPromptTokens();
            completion += l.getCompletionTokens();
            if (l.isSuccess()) {
                ok++;
                if (l.getDurationMs() != null) {
                    durationSum += l.getDurationMs();
                    durationCount++;
                }
            } else {
                failed++;
            }
            long[] f = byFeature.computeIfAbsent(l.getFeature(), k -> new long[2]);
            f[0]++;
            f[1] += l.getTotalTokens();
        }

        long budget = Math.max(monthlyTokenBudget, 1);
        long remaining = Math.max(budget - used, 0);

        List<AiUsageResponse.FeatureUsage> features = new ArrayList<>();
        byFeature.forEach((k, v) -> features.add(new AiUsageResponse.FeatureUsage(k, v[0], v[1])));

        List<AiUsageResponse.RecentCall> recent = repository.findAllByOrderByCreatedAtDesc(Pageable.ofSize(10)).stream()
                .map(l -> new AiUsageResponse.RecentCall(l.getCreatedAt(), l.getFeature(), l.getModel(),
                        l.getTotalTokens(), l.isSuccess(), l.getErrorMessage(), l.getDurationMs()))
                .toList();

        AiUsageResponse.RateLimit rateLimit = repository.latestRateLimitSnapshot()
                .map(l -> new AiUsageResponse.RateLimit(l.getLimitRequests(), l.getRemainingRequests(),
                        l.getLimitTokens(), l.getRemainingTokens(), l.getResetRequests(), l.getResetTokens(),
                        l.getCreatedAt()))
                .orElse(null);

        long avg = ok > 0 ? Math.round((double) used / ok) : 0;

        return AiUsageResponse.builder()
                .configured(keyConfig.isConfigured())
                .provider(keyConfig.getProvider())
                .model(keyConfig.getModel())
                .monthlyTokenBudget(budget)
                .tokensUsedThisMonth(used)
                .tokensRemaining(remaining)
                .percentUsed(Math.round(used * 1000.0 / budget) / 10.0)
                .promptTokensThisMonth(prompt)
                .completionTokensThisMonth(completion)
                .requestsThisMonth(ok + failed)
                .failedRequestsThisMonth(failed)
                .avgTokensPerRequest(avg)
                .successRate(ok + failed > 0 ? Math.round(ok * 1000.0 / (ok + failed)) / 10.0 : null)
                .avgLatencyMs(durationCount > 0 ? Math.round((double) durationSum / durationCount) : null)
                .estimatedCallsLeft(avg > 0 ? remaining / avg : null)
                .quotaRenews(LocalDate.now().withDayOfMonth(1).plusMonths(1))
                .byFeature(features)
                .rateLimit(rateLimit)
                .recentCalls(recent)
                .build();
    }
}
