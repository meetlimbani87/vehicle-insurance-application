package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.modules.ai.dto.AiUsageResponse;
import com.insurance.vehicle.modules.ai.entity.AiUsageLog;
import com.insurance.vehicle.modules.ai.repository.AiUsageLogRepository;
import com.insurance.vehicle.modules.ai.service.AiKeyConfigService;
import com.insurance.vehicle.modules.ai.service.AiUsageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AiUsageServiceTest {

    private AiUsageLogRepository repository;
    private AiKeyConfigService keys;
    private AiUsageService service;

    @BeforeEach
    void setUp() {
        repository = mock(AiUsageLogRepository.class);
        keys = new AiKeyConfigService();
        ReflectionTestUtils.setField(keys, "defaultApiKey", "");
        ReflectionTestUtils.setField(keys, "defaultOpenAiModel", "gpt-4o-mini");
        ReflectionTestUtils.setField(keys, "defaultGeminiModel", "gemini-x");
        ReflectionTestUtils.setField(keys, "defaultClaudeModel", "claude-x");
        service = new AiUsageService(repository, keys);
        ReflectionTestUtils.setField(service, "monthlyTokenBudget", 1000L);
    }

    private AiUsageLog log(String feature, int tokens, boolean ok, Integer ms) {
        return AiUsageLog.builder().feature(feature).provider("OpenAI").model("m").promptTokens(tokens / 2).completionTokens(tokens - tokens / 2)
                .totalTokens(tokens).success(ok).durationMs(ms).createdAt(LocalDateTime.now()).build();
    }

    @Test
    void totalsComeFromTheLoggedCalls_andRemainingIsBudgetMinusUsed() {
        keys.setConfig("openai", null, "sk-test-abcdefghijkl");
        when(repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any())).thenReturn(List.of(
                log("claim-assessment", 200, true, 1000), log("damage-vision", 100, true, 3000), log("claim-assessment", 0, false, 500)));
        when(repository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(List.of());
        when(repository.latestRateLimitSnapshot()).thenReturn(Optional.empty());

        AiUsageResponse r = service.getUsage();
        assertTrue(r.isConfigured());
        assertEquals(300, r.getTokensUsedThisMonth());
        assertEquals(700, r.getTokensRemaining());
        assertEquals(30.0, r.getPercentUsed());
        assertEquals(3, r.getRequestsThisMonth());
        assertEquals(1, r.getFailedRequestsThisMonth());
        assertEquals(150, r.getAvgTokensPerRequest());
        assertEquals(4, r.getEstimatedCallsLeft());
        assertEquals(66.7, r.getSuccessRate());
        assertEquals(2000, r.getAvgLatencyMs());
    }

    @Test
    void groupsCallsAndTokensByFeature() {
        when(repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any())).thenReturn(List.of(
                log("claim-assessment", 100, true, 1), log("claim-assessment", 50, true, 1), log("damage-vision", 25, true, 1)));
        when(repository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(List.of());
        when(repository.latestRateLimitSnapshot()).thenReturn(Optional.empty());

        var features = service.getUsage().getByFeature();
        assertEquals(2, features.size());
        var claim = features.stream().filter(f -> f.feature().equals("claim-assessment")).findFirst().orElseThrow();
        assertEquals(2, claim.calls());
        assertEquals(150, claim.tokens());
    }

    @Test
    void withNoCallsYet_nothingIsInvented() {
        when(repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any())).thenReturn(List.of());
        when(repository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(List.of());
        when(repository.latestRateLimitSnapshot()).thenReturn(Optional.empty());

        AiUsageResponse r = service.getUsage();
        assertFalse(r.isConfigured());
        assertEquals(0, r.getTokensUsedThisMonth());
        assertEquals(1000, r.getTokensRemaining());
        assertNull(r.getSuccessRate());
        assertNull(r.getAvgLatencyMs());
        assertNull(r.getEstimatedCallsLeft());
        assertNull(r.getRateLimit());
    }

    @Test
    void remainingNeverGoesBelowZero() {
        when(repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any())).thenReturn(List.of(log("x", 5000, true, 1)));
        when(repository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(List.of());
        when(repository.latestRateLimitSnapshot()).thenReturn(Optional.empty());
        assertEquals(0, service.getUsage().getTokensRemaining());
    }

    @Test
    void surfacesTheProvidersLatestRateLimitSnapshot() {
        AiUsageLog withLimits = log("x", 10, true, 1);
        withLimits.setLimitTokens(200000);
        withLimits.setRemainingTokens(150000);
        when(repository.findByCreatedAtGreaterThanEqualOrderByCreatedAtDesc(any())).thenReturn(List.of());
        when(repository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(List.of());
        when(repository.latestRateLimitSnapshot()).thenReturn(Optional.of(withLimits));

        var rl = service.getUsage().getRateLimit();
        assertEquals(200000, rl.limitTokens());
        assertEquals(150000, rl.remainingTokens());
    }

    @Test
    void recordTruncatesAVeryLongErrorMessageBeforeSaving() {
        AiUsageLog entry = log("x", 0, false, 1);
        entry.setErrorMessage("e".repeat(900));
        service.record(entry);
        verify(repository).save(entry);
        assertEquals(500, entry.getErrorMessage().length());
    }
}
