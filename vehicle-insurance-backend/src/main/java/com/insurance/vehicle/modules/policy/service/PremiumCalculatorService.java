package com.insurance.vehicle.modules.policy.service;

import org.springframework.stereotype.Service;

import java.time.Year;

@Service
public class PremiumCalculatorService {
    private static final int BASE_TWO_WHEELER = 3000;
    private static final int BASE_CAR = 10000;
    private static final int BASE_SUV = 18000;
    private static final int BASE_COMMERCIAL = 14000;

    private static final int AGE_SURCHARGE_PER_YEAR = 300;
    private static final int AGE_THRESHOLD_YEARS = 5;

    public int calculate(String vehicleType, String coverageType, String vehicleYear) {
        int base = baseRateFor(vehicleType);
        double coverageFactor = coverageFactorFor(coverageType);
        int ageSurcharge = ageSurcharge(vehicleYear);

        return (int) Math.round(base * coverageFactor) + ageSurcharge;
    }

    private int baseRateFor(String vehicleType) {
        return switch (vehicleType) {
            case "two-wheeler" -> BASE_TWO_WHEELER;
            case "car" -> BASE_CAR;
            case "suv" -> BASE_SUV;
            case "commercial" -> BASE_COMMERCIAL;
            default -> BASE_CAR;
        };
    }

    private double coverageFactorFor(String coverageType) {
        return switch (coverageType) {
            case "comprehensive" -> 1.5;
            case "own-damage" -> 1.2;
            case "third-party" -> 1.0;
            default -> 1.0;
        };
    }

    private int ageSurcharge(String vehicleYear) {
        int currentYear = Year.now().getValue();
        int age = currentYear - Integer.parseInt(vehicleYear);
        int yearsOverThreshold = Math.max(0, age - AGE_THRESHOLD_YEARS);
        return yearsOverThreshold * AGE_SURCHARGE_PER_YEAR;
    }
}
