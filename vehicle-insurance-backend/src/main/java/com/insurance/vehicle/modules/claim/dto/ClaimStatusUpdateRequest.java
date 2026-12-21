package com.insurance.vehicle.modules.claim.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ClaimStatusUpdateRequest {
    @Pattern(regexp = "^(Under Review|Approved|Rejected|Closed)$", message = "Invalid status")
    private String status;
}
