package com.insurance.vehicle.modules.claim.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ClaimCostEntryRequest {
    @NotNull(message = "Enter a valid amount")
    @Positive(message = "Enter a valid amount")
    private Integer amount;

    @Size(max = 500, message = "Note is too long")
    private String note;
}
