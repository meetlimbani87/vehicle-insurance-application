package com.insurance.vehicle.modules.ai.controller;

import com.insurance.vehicle.modules.ai.service.AiModeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/ai/mode")
public class AiModeController {
    private final AiModeService aiModeService;

    public AiModeController(AiModeService aiModeService) {
        this.aiModeService = aiModeService;
    }

    @GetMapping
    public ResponseEntity<Map<String, String>> get() {
        return ResponseEntity.ok(Map.of("mode", aiModeService.getDefaultMode()));
    }
}
