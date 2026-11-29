package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.modules.ai.service.AiKeyConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class AiKeyConfigServiceTest {
    private AiKeyConfigService service;

    @BeforeEach
    void setUp() {
        service = new AiKeyConfigService();
        ReflectionTestUtils.setField(service, "defaultApiKey", "");
        ReflectionTestUtils.setField(service, "defaultOpenAiModel", "gpt-4o-mini");
        ReflectionTestUtils.setField(service, "defaultGeminiModel", "gemini-3.5-flash-lite");
        ReflectionTestUtils.setField(service, "defaultClaudeModel", "claude-haiku-5-5");
    }

    @Test
    void notConfigured_byDefault() {
        assertFalse(service.isConfigured());
        assertNull(service.getMaskedKey());
    }

    @Test
    void chosenProviderAndModel_areUsed() {
        service.setConfig("claude", "claude-sonnet-5-5", "sk-ant-secret-value");
        assertEquals("Claude", service.getProvider());
        assertEquals("claude-sonnet-5-5", service.getModel());
        assertTrue(service.getChatUrl().contains("anthropic.com"));
    }

    @Test
    void missingModel_fallsBackToCheapestDefaultOfThatProvider() {
        service.setConfig("gemini", null, "AQ.something-long");
        assertEquals("gemini-3.5-flash-lite", service.getModel());
        service.setConfig("openai", null, "sk-something-long");
        assertEquals("gpt-4o-mini", service.getModel());
        service.setConfig("claude", null, "sk-ant-something");
        assertEquals("claude-haiku-5-5", service.getModel());
    }

    @Test
    void withoutExplicitProvider_isDetectedFromKeyPrefix() {
        service.setConfig(null, null, "sk-ant-abc123456");
        assertEquals("Claude", service.getProvider());
        service.setConfig(null, null, "AIzaSyABCDEFG");
        assertEquals("Gemini", service.getProvider());
        service.setConfig(null, null, "sk-proj-abc123456");
        assertEquals("OpenAI", service.getProvider());
    }

    @Test
    void maskedKey_revealsNoCharactersOfTheKey() {
        String key = "sk-proj-VERYSECRETKEY1234";
        service.setConfig("openai", null, key);
        String masked = service.getMaskedKey();
        assertEquals(AiKeyConfigService.MASK, masked);
        assertFalse(masked.contains("sk-"));
        assertFalse(masked.contains("1234"));
    }

    @Test
    void failedKeyCanBeRolledBack() {
        service.setConfig("gemini", null, "AQ.first-key-value");
        AiKeyConfigService.Snapshot before = service.snapshot();
        service.setConfig("openai", "gpt-4o", "sk-second-key-value");
        service.restore(before);
        assertEquals("Gemini", service.getProvider());
        assertEquals("AQ.first-key-value", service.getApiKey());
    }

    @Test
    void removingKey_alsoDisablesTheKeyFromConfig() {
        ReflectionTestUtils.setField(service, "defaultApiKey", "AQ.from-config-file");
        assertTrue(service.isConfigured());
        service.clearApiKey();
        assertFalse(service.isConfigured());
        service.setConfig(null, null, "AQ.new-key-value");
        assertTrue(service.isConfigured());
    }

    @Test
    void unknownProvider_isRejectedByNormalizer() {
        assertNull(AiKeyConfigService.normalizeProvider("llama"));
        assertEquals("Claude", AiKeyConfigService.normalizeProvider(" CLAUDE "));
    }
}
