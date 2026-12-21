package com.insurance.vehicle.modules.ai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AiKeyConfigService {
    public static final String OPENAI = "OpenAI";
    public static final String GEMINI = "Gemini";
    public static final String CLAUDE = "Claude";

    public static final String MASK = "••••••••";

    private static final String OPENAI_URL = "https://api.openai.com/v1/chat/completions";
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
    private static final String CLAUDE_URL = "https://api.anthropic.com/v1/messages";

    public record ProviderPreset(String id, String label, String defaultModel, List<String> models) {}

    public record Snapshot(String key, String model, String provider, boolean defaultKeyDisabled) {}

    @Value("${openai.api-key:}")
    private String defaultApiKey;

    @Value("${openai.model:gpt-4o-mini}")
    private String defaultOpenAiModel;

    @Value("${ai.gemini-model:gemini-3.5-flash-lite}")
    private String defaultGeminiModel;

    @Value("${ai.claude-model:claude-haiku-5-5}")
    private String defaultClaudeModel;

    private volatile String dynamicApiKey;
    private volatile String dynamicModel;
    private volatile String dynamicProvider;
    private volatile boolean defaultKeyDisabled;

    public String getApiKey() {
        String dyn = dynamicApiKey;
        if (dyn != null && !dyn.isBlank()) {
            return dyn;
        }
        return defaultKeyDisabled ? "" : defaultApiKey;
    }

    public static String normalizeProvider(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase()) {
            case "openai" -> OPENAI;
            case "gemini" -> GEMINI;
            case "claude" -> CLAUDE;
            default -> null;
        };
    }

    public void setConfig(String provider, String model, String key) {
        if (key == null || key.isBlank()) return;
        this.dynamicApiKey = key.trim();
        this.dynamicProvider = normalizeProvider(provider);
        this.dynamicModel = (model != null && !model.isBlank()) ? model.trim() : null;
        this.defaultKeyDisabled = false;
    }

    public void clearApiKey() {
        this.dynamicApiKey = null;
        this.dynamicModel = null;
        this.dynamicProvider = null;
        this.defaultKeyDisabled = true;
    }

    public Snapshot snapshot() {
        return new Snapshot(dynamicApiKey, dynamicModel, dynamicProvider, defaultKeyDisabled);
    }

    public void restore(Snapshot s) {
        this.dynamicApiKey = s.key();
        this.dynamicModel = s.model();
        this.dynamicProvider = s.provider();
        this.defaultKeyDisabled = s.defaultKeyDisabled();
    }

    public boolean isConfigured() {
        String key = getApiKey();
        return key != null && !key.isBlank();
    }

    public String getProvider() {
        String dyn = dynamicProvider;
        if (dyn != null) return dyn;
        String key = getApiKey();
        if (key != null) {
            if (key.startsWith("sk-ant-")) return CLAUDE;
            if (key.startsWith("AIza") || key.startsWith("AQ.")) return GEMINI;
        }
        return OPENAI;
    }

    public String getChatUrl() {
        return switch (getProvider()) {
            case GEMINI -> GEMINI_URL;
            case CLAUDE -> CLAUDE_URL;
            default -> OPENAI_URL;
        };
    }

    public String getModel() {
        String dyn = dynamicModel;
        if (dyn != null && !dyn.isBlank()) {
            return dyn;
        }
        return defaultModelFor(getProvider());
    }

    public String defaultModelFor(String provider) {
        return switch (provider) {
            case GEMINI -> defaultGeminiModel;
            case CLAUDE -> defaultClaudeModel;
            default -> defaultOpenAiModel;
        };
    }

    public List<ProviderPreset> presets() {
        return List.of(
                new ProviderPreset("gemini", GEMINI, defaultGeminiModel,
                        distinct(defaultGeminiModel, "gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-3.8-flash")),
                new ProviderPreset("openai", OPENAI, defaultOpenAiModel,
                        distinct(defaultOpenAiModel, "gpt-4o-mini", "gpt-4o")),
                new ProviderPreset("claude", CLAUDE, defaultClaudeModel,
                        distinct(defaultClaudeModel, "claude-haiku-5-5", "claude-sonnet-5-5", "claude-opus-5-5")));
    }

    private static List<String> distinct(String... models) {
        return java.util.Arrays.stream(models).distinct().toList();
    }

    public String getMaskedKey() {
        return isConfigured() ? MASK : null;
    }
}
