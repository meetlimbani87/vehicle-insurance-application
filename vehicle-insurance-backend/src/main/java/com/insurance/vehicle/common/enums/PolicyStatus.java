package com.insurance.vehicle.common.enums;

public enum PolicyStatus {
    ACTIVE,
    EXPIRED,
    RENEWED,
    CANCELLED,
    PENDING;

    public String toDisplayValue() {
        String lower = name().toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
