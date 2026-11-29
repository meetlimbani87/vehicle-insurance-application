package com.insurance.vehicle.modules.ai.assessment;

import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.Calculation;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.CostComponent;
import com.insurance.vehicle.modules.ai.assessment.ClaimCalculator.Terms;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClaimCalculatorTest {

    private final ClaimCalculator calculator = new ClaimCalculator();

    private CostComponent part(String name, String material, int cost) {
        return CostComponent.builder().component(name).materialType(material).estimatedCost(cost).covered(true).build();
    }

    @Test
    void zeroDepreciation_noDepreciationAndDeductiblesApplied() {
        List<CostComponent> comps = List.of(part("Bumper", "plastic", 12000), part("Fender", "metal", 8500), part("Labour", "labour", 5000));
        Calculation c = calculator.fromComponents("AI_ESTIMATE", "AI", comps, new Terms(680000, 2000, 1000, true, 3), true);
        assertEquals(25500, c.getGrossAmount());
        assertEquals(0, c.getDepreciationAmount());
        assertEquals(3000, c.getTotalDeductible());
        assertEquals(22500, c.getPayable());
        assertTrue(c.isDeductibleComplete());
    }

    @Test
    void withoutZeroDepreciation_partsAreDepreciatedByMaterial_labourIsNot() {
        List<CostComponent> comps = List.of(part("Bumper", "plastic", 10000), part("Panel", "metal", 10000), part("Glass", "glass", 10000), part("Labour", "labour", 10000));
        Calculation c = calculator.fromComponents("AI_ESTIMATE", "AI", comps, new Terms(null, 0, 0, false, 3), true);
        assertEquals(5000 + 2500, c.getDepreciationAmount(), "plastic 50% + metal 25% at 3 years; glass and labour none");
    }

    @Test
    void metalDepreciationFollowsVehicleAge_andUnknownAgeIsNotGuessed() {
        assertEquals(5, ClaimCalculator.depreciationPercent("metal", 0));
        assertEquals(10, ClaimCalculator.depreciationPercent("metal", 1));
        assertEquals(15, ClaimCalculator.depreciationPercent("metal", 2));
        assertEquals(25, ClaimCalculator.depreciationPercent("metal", 3));
        assertEquals(35, ClaimCalculator.depreciationPercent("metal", 4));
        assertEquals(40, ClaimCalculator.depreciationPercent("metal", 7));
        assertEquals(50, ClaimCalculator.depreciationPercent("metal", 12));
        assertEquals(0, ClaimCalculator.depreciationPercent("metal", null));
        assertEquals(50, ClaimCalculator.depreciationPercent("rubber", null));
        assertEquals(30, ClaimCalculator.depreciationPercent("fibre", null));
        assertEquals(0, ClaimCalculator.depreciationPercent("paint", 5));
    }

    @Test
    void unconfirmedZeroDepreciation_isFlaggedAsAnEstimate() {
        Calculation c = calculator.fromComponents("AI_ESTIMATE", "AI", List.of(part("Bumper", "plastic", 10000)), new Terms(null, 0, 0, null, null), true);
        assertTrue(c.getNotes().stream().anyMatch(n -> n.contains("not confirmed")));
    }

    @Test
    void nonPayableComponents_areExcluded() {
        CostComponent excluded = CostComponent.builder().component("Old dent").estimatedCost(4000).covered(false).exclusionReason("Pre-existing").build();
        Calculation c = calculator.fromComponents("AI_ESTIMATE", "AI", List.of(part("Bumper", "labour", 6000), excluded), new Terms(null, 1000, 0, true, 1), true);
        assertEquals(4000, c.getExcludedAmount());
        assertEquals(6000 - 1000, c.getPayable());
    }

    @Test
    void payableNeverGoesBelowZero_andNeverAboveIdv() {
        Calculation low = calculator.fromLumpSum("GARAGE_QUOTATION", "Garage", 1500, new Terms(null, 2000, 1000, true, null), true);
        assertEquals(0, low.getPayable());
        Calculation capped = calculator.fromLumpSum("GARAGE_QUOTATION", "Garage", 900000, new Terms(680000, 0, 0, true, null), true);
        assertEquals(680000, capped.getPayable());
        assertTrue(capped.getNotes().stream().anyMatch(n -> n.contains("capped at the IDV")));
    }

    @Test
    void missingDeductibles_areReportedAsIncomplete() {
        Calculation c = calculator.fromLumpSum("GARAGE_QUOTATION", "Garage", 10000, new Terms(null, 2000, null, true, null), true);
        assertFalse(c.isDeductibleComplete());
        assertEquals(2000, c.getTotalDeductible());
        assertTrue(c.getNotes().stream().anyMatch(n -> n.contains("voluntary")));
        Calculation none = calculator.fromLumpSum("GARAGE_QUOTATION", "Garage", 10000, new Terms(null, null, null, true, null), true);
        assertNull(none.getTotalDeductible());
    }

    @Test
    void surveyorApprovedBasis_isNotMarkedPreliminary() {
        Calculation c = calculator.fromLumpSum("SURVEYOR_APPROVED", "Surveyor", 30000, new Terms(null, 0, 0, true, null), false);
        assertFalse(c.isPreliminary());
    }
}
