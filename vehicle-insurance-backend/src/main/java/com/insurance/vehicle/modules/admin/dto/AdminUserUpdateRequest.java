package com.insurance.vehicle.modules.admin.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AdminUserUpdateRequest {
    @Pattern(regexp = "^(Active|Suspended)$", message = "Invalid status")
    private String status;
}
