package com.insurance.vehicle.modules.claim.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class ClaimActualAmountRequest {
    @NotNull(message = "Enter a valid amount")
    @Positive(message = "Enter a valid amount")
    private Integer actualAmount;
}
