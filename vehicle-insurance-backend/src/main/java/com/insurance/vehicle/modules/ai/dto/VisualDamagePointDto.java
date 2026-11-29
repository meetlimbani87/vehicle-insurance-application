package com.insurance.vehicle.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VisualDamagePointDto {
    private String area;
    private String severity;
    private Integer visualConfidence;
    private String description;
    private String detectedFromPhoto;
}
