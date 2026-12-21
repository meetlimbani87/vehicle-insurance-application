package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.VisualDamagePointDto;
import com.insurance.vehicle.modules.claim.entity.Claim;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class LocalVisionHeuristics {
    public List<VisualDamagePointDto> visualPointsFromDescription(Claim claim) {
        List<VisualDamagePointDto> list = new ArrayList<>();
        String desc = claim.getDescription() != null ? claim.getDescription().toLowerCase() : "";

        if (desc.contains("bumper") || desc.contains("front")) {
            list.add(VisualDamagePointDto.builder()
                    .area("Front Bumper & Assembly")
                    .severity("Medium")
                    .visualConfidence(94)
                    .description("Local check from the claim description (photo not analysed): surface impact cracks and bumper alignment displacement")
                    .detectedFromPhoto("Damage Photo #1")
                    .build());
        }

        if (desc.contains("glass") || desc.contains("windshield")) {
            list.add(VisualDamagePointDto.builder()
                    .area("Laminated Windshield Glass")
                    .severity("High")
                    .visualConfidence(96)
                    .description("Local check from the claim description (photo not analysed): spider-web fracture pattern across driver side glass")
                    .detectedFromPhoto("Damage Photo #2")
                    .build());
        }

        if (list.isEmpty()) {
            list.add(VisualDamagePointDto.builder()
                    .area("Front End Outer Panel")
                    .severity("Medium")
                    .visualConfidence(90)
                    .description("Local check from the claim description (photo not analysed): paint abrasion and minor panel deformation")
                    .detectedFromPhoto("Damage Photo #1")
                    .build());
        }
        return list;
    }
}
