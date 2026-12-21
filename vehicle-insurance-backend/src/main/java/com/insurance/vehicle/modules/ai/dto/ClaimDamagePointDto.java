package com.insurance.vehicle.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClaimDamagePointDto {
    private String area;
    private String severity;
    private String description;
    private Integer estimatedRepairCost;
    private Boolean isCovered;
    private String materialType;
    private String costBasis;
    private Integer costLow;
    private Integer costHigh;
    private String exclusionReason;
}
