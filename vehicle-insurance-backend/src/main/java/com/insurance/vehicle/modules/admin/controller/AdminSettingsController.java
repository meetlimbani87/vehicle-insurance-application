package com.insurance.vehicle.modules.admin.controller;

import com.insurance.vehicle.common.exception.AiProviderException;
import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.modules.ai.service.AiKeyConfigService;
import com.insurance.vehicle.modules.ai.service.OpenAiHttpClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/admin/settings/ai-key")
public class AdminSettingsController {
    private static final Pattern MODEL_NAME = Pattern.compile("^[A-Za-z0-9._:/\\-]{1,100}$");

    private final AiKeyConfigService aiKeyConfigService;
    private final OpenAiHttpClient aiClient;

    public AdminSettingsController(AiKeyConfigService aiKeyConfigService, OpenAiHttpClient aiClient) {
        this.aiKeyConfigService = aiKeyConfigService;
        this.aiClient = aiClient;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> getAiKeyStatus() {
        return ResponseEntity.ok(status(null));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> updateAiKey(@RequestBody Map<String, String> body) {
        String apiKey = body.get("apiKey");
        if (apiKey == null || apiKey.isBlank()) {
            throw new BadRequestException("Please enter an API key.");
        }
        String provider = body.get("provider");
        if (provider != null && !provider.isBlank() && AiKeyConfigService.normalizeProvider(provider) == null) {
            throw new BadRequestException("Unknown provider. Choose Gemini, OpenAI or Claude.");
        }
        String model = body.get("model");
        if (model != null && !model.isBlank() && !MODEL_NAME.matcher(model.trim()).matches()) {
            throw new BadRequestException("That model name is not valid.");
        }

        AiKeyConfigService.Snapshot previous = aiKeyConfigService.snapshot();
        aiKeyConfigService.setConfig(provider, model, apiKey);
        try {
            aiClient.chatJson("key-check", List.of(
                    Map.of("role", "system", "content", "You are a connectivity check. Reply with a JSON object only."),
                    Map.of("role", "user", "content", "Return the JSON {\"ok\": true}")));
        } catch (AiProviderException e) {
            aiKeyConfigService.restore(previous);
            throw new BadRequestException("Settings were not saved. " + e.getMessage());
        }

        return ResponseEntity.ok(status("AI settings saved and verified."));
    }

    @DeleteMapping
    public ResponseEntity<Map<String, Object>> clearAiKey() {
        aiKeyConfigService.clearApiKey();
        return ResponseEntity.ok(status("AI API key removed. AI features will report that AI is not configured until a new key is added."));
    }

    private Map<String, Object> status(String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        if (message != null) {
            response.put("success", true);
            response.put("message", message);
        }
        response.put("configured", aiKeyConfigService.isConfigured());
        response.put("maskedKey", aiKeyConfigService.getMaskedKey());
        response.put("provider", aiKeyConfigService.getProvider());
        response.put("model", aiKeyConfigService.getModel());
        response.put("providers", aiKeyConfigService.presets());
        return response;
    }
}
