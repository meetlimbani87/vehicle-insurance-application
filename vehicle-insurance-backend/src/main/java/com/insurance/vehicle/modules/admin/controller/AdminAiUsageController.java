package com.insurance.vehicle.modules.admin.controller;

import com.insurance.vehicle.modules.ai.dto.AiUsageResponse;
import com.insurance.vehicle.modules.ai.service.AiUsageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/settings/ai-usage")
public class AdminAiUsageController {
    private final AiUsageService aiUsageService;

    public AdminAiUsageController(AiUsageService aiUsageService) {
        this.aiUsageService = aiUsageService;
    }

    @GetMapping
    public ResponseEntity<AiUsageResponse> getUsage() {
        return ResponseEntity.ok(aiUsageService.getUsage());
    }
}
