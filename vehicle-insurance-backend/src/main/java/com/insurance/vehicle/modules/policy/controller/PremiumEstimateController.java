package com.insurance.vehicle.modules.policy.controller;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.modules.policy.service.PremiumCalculatorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Year;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/policies/premium-estimate")
public class PremiumEstimateController {

    private static final Set<String> VEHICLE_TYPES = Set.of("two-wheeler", "car", "suv", "commercial");
    private static final Set<String> COVERAGE_TYPES = Set.of("comprehensive", "third-party", "own-damage");

    private final PremiumCalculatorService calculator;

    public PremiumEstimateController(PremiumCalculatorService calculator) {
        this.calculator = calculator;
    }

    @GetMapping
    public ResponseEntity<Map<String, Integer>> estimate(
            @RequestParam String vehicleType,
            @RequestParam String coverageType,
            @RequestParam String vehicleYear
    ) {
        if (!VEHICLE_TYPES.contains(vehicleType)) {
            throw new BadRequestException("Unknown vehicle type");
        }
        if (!COVERAGE_TYPES.contains(coverageType)) {
            throw new BadRequestException("Unknown coverage type");
        }
        int year;
        try {
            year = Integer.parseInt(vehicleYear);
        } catch (NumberFormatException e) {
            throw new BadRequestException("Enter a valid 4-digit year");
        }
        if (vehicleYear.length() != 4 || year > Year.now().getValue() + 1) {
            throw new BadRequestException("Enter a valid 4-digit year");
        }
        return ResponseEntity.ok(Map.of("premium", calculator.calculate(vehicleType, coverageType, vehicleYear)));
    }
}
