package com.insurance.vehicle.modules.claim.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ClaimCreateRequest {
    @NotBlank(message = "Select a policy")
    private String policyId;

    @NotBlank(message = "Date is required")
    private String accidentDate;

    @Size(min = 3, message = "Location is required")
    private String location;

    @Size(min = 20, message = "Describe the incident in at least 20 characters")
    private String description;
}
