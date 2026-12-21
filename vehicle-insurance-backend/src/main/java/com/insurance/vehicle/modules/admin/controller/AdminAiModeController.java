package com.insurance.vehicle.modules.admin.controller;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.modules.ai.service.AiModeService;
import com.insurance.vehicle.modules.ai.service.LocalOcrService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin/settings/ai-mode")
public class AdminAiModeController {
    private final AiModeService aiModeService;
    private final LocalOcrService localOcrService;

    public AdminAiModeController(AiModeService aiModeService, LocalOcrService localOcrService) {
        this.aiModeService = aiModeService;
        this.localOcrService = localOcrService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> get() {
        return ResponseEntity.ok(status());
    }

    @PutMapping
    public ResponseEntity<Map<String, Object>> set(@RequestBody Map<String, String> body) {
        String mode = AiModeService.normalize(body.get("mode"));
        if (mode == null) {
            throw new BadRequestException("Mode must be 'api' or 'local'.");
        }
        aiModeService.setDefaultMode(mode);
        return ResponseEntity.ok(status());
    }

    private Map<String, Object> status() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("mode", aiModeService.getDefaultMode());
        r.put("ocrAvailable", localOcrService.isAvailable());
        return r;
    }
}
