package com.insurance.vehicle.modules.ai.assessment;

import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.*;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessmentEngine.Input;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessmentEngine.PaymentFact;
import com.insurance.vehicle.modules.ai.dto.*;
import com.insurance.vehicle.modules.ai.service.OpenAiDamageVisionClient.VisionAnalysisResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClaimAssessmentEngineTest {
    private final ClaimAssessmentEngine engine = new ClaimAssessmentEngine(new DescriptionAnalyzer(), new ClaimCalculator());

    static final String GOOD_DESCRIPTION = "I was driving my Hyundai Creta SX (GJ05AB1234) near Science City Road, Ahmedabad, on 05/12/2026 "
            + "at around 10:30 AM. While changing lanes, another vehicle hit the front-right side of my car. The front bumper, right fender, "
            + "headlight and wheel-arch area were damaged. The road was wet due to rain. Fortunately, nobody suffered any major injuries.";

    private PolicyExtractionResult documentTerms() {
        PolicyExtractionResult r = new PolicyExtractionResult();
        r.setPolicyNumber("SSG MOT 2026 0048213");
        r.setPolicyholderName("Rahul Mehta");
        ExtractedVehicleDto v = new ExtractedVehicleDto();
        v.setRegistrationNo("GJ05AB1234");
        v.setMake("Hyundai");
        v.setModel("Creta SX");
        v.setYear(2022);
        v.setVehicleType("suv");
        r.setVehicle(v);
        ExtractedCoverageDto c = new ExtractedCoverageDto();
        c.setStartDate("2026-12-01");
        c.setEndDate("2027-12-01");
        c.setCoverageType("Comprehensive");
        c.setInsuredDeclaredValue("₹6,80,000");
        c.setCompulsoryDeductible("₹2,000");
        c.setVoluntaryDeductible("₹1,000");
        c.setAddOns(List.of("Zero Depreciation", "Roadside Assistance"));
        r.setCoverage(c);
        return r;
    }

    private ClaimDamagePointDto comp(String area, String material, int cost) {
        return ClaimDamagePointDto.builder().area(area).materialType(material).estimatedRepairCost(cost).isCovered(true)
                .costBasis("estimated for " + area).severity("Medium").description(area).build();
    }

    private ClaimAiAssessmentResult aiResult(int... costs) {
        ClaimAiAssessmentResult ai = new ClaimAiAssessmentResult();
        ai.setEligibility("Eligible");
        ai.setConfidence(0.9);
        ai.setDamagePoints(List.of(
                comp("Front bumper replacement", "plastic", 12000),
                comp("Right fender repair and repainting", "metal", 8500),
                comp("Right headlight assembly", "plastic", 9500),
                comp("Wheel-arch trim", "plastic", 2500),
                comp("Labour and painting", "labour", 5000)));
        ai.setDescriptionReview(DescriptionReview.builder().consistent(true).build());
        return ai;
    }

    private VisionAnalysisResponse vision(boolean vehicle, boolean clear, String reg) {
        return VisionAnalysisResponse.builder().photosAnalysed(2).containsVehicle(vehicle).imageClear(clear)
                .detectedMake("Hyundai").detectedModel("Creta").detectedRegistration(reg).photoConsistencyScore(90)
                .damageItems(vehicle ? List.of(
                        item("Front bumper", "front", "crack", 92), item("Right front fender", "front-right", "dent", 88),
                        item("Right headlight", "front-right", "broken", 85), item("Right wheel-arch trim", "front-right", "broken", 70),
                        item("Front-right body panel", "front-right", "scratch", 80)) : List.of())
                .build();
    }

    private DamageItem item(String component, String loc, String type, int conf) {
        return DamageItem.builder().component(component).location(loc).damageType(type).severity("Medium").confidence(conf).description(component).build();
    }

    private Input.InputBuilder base() {
        return Input.builder().claimId(UUID.randomUUID()).mode("api").aiSourceLabel("test-model")
                .accidentDate(LocalDate.of(2026, 12, 5)).description(GOOD_DESCRIPTION)
                .claimRegistration("GJ05AB1234").claimMake("Hyundai").claimModel("Creta SX")
                .photoCount(2).documentCount(1)
                .policyNumber("SSG/MOT/2026/0048213").policyStart(LocalDate.of(2026, 12, 1)).policyEnd(LocalDate.of(2027, 12, 1))
                .policyStatus("ACTIVE").coverageType("comprehensive").holderName("Rahul Mehta")
                .vehicleRegistration("GJ05AB1234").vehicleMake("Hyundai").vehicleModel("Creta SX").vehicleYear("2022").vehicleType("suv")
                .documentTerms(documentTerms()).ai(aiResult()).vision(vision(true, true, "GJ05AB1234"))
                .payments(List.of(
                        new PaymentFact(1, 7000, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), "Paid"),
                        new PaymentFact(2, 7000, LocalDate.of(2027, 3, 1), null, "Pending")))
                .today(LocalDate.of(2026, 12, 20));
    }

    private Check check(ClaimAssessment a, String id) {
        return a.getCategories().stream().flatMap(c -> c.getChecks().stream()).filter(k -> k.getId().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("no check " + id));
    }

    private Category category(ClaimAssessment a, String id) {
        return a.getCategories().stream().filter(c -> c.getId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void completeAndConsistentClaim_isEligible_butScoreIsNotAnApprovalProbability() {
        ClaimAssessment a = engine.assess(base().build());
        assertEquals("Eligible", a.getEligibility());
        assertTrue(a.getEligibilityMatchScore() >= 75, "score " + a.getEligibilityMatchScore());
        assertTrue(a.getDisclaimer().contains("not the probability"));
        assertEquals(List.of(40, 30, 20, 10), a.getCategories().stream().map(Category::getWeightPercent).toList());
        assertTrue(a.getCriticalFailures().isEmpty());
    }

    @Test
    void test3_accidentBeforePolicyStart_failsAndIsIneligible() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12)).build());
        Check period = check(a, "pol_period");
        assertEquals(ClaimAssessment.FAILED, period.getStatus());
        assertTrue(period.getMessage().contains("had not started"));
        assertTrue(period.getMessage().contains("01/12/2026") && period.getMessage().contains("12/11/2026"));
        assertEquals("Ineligible", a.getEligibility());
        assertFalse(a.getCriticalFailures().isEmpty());
    }

    @Test
    void test4_accidentDuringPolicyPeriod_passesDateValidation() {
        ClaimAssessment a = engine.assess(base().build());
        assertEquals(ClaimAssessment.PASSED, check(a, "pol_period").getStatus());
        assertEquals(ClaimAssessment.PASSED, a.getPolicy().getValidityStatus());
    }

    @Test
    void test10_expiredPolicy_accidentAfterEnd_failsEligibility() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2027, 12, 2)).policyStatus("EXPIRED").build());
        assertEquals(ClaimAssessment.FAILED, check(a, "pol_period").getStatus());
        assertEquals(ClaimAssessment.FAILED, check(a, "pol_status").getStatus());
        assertEquals("Ineligible", a.getEligibility());
    }

    @Test
    void policyStartAndEndDays_areInclusive() {
        assertEquals(ClaimAssessment.PASSED, check(engine.assess(base().accidentDate(LocalDate.of(2026, 12, 1)).build()), "pol_period").getStatus());
        assertEquals(ClaimAssessment.PASSED, check(engine.assess(base().accidentDate(LocalDate.of(2027, 12, 1)).build()), "pol_period").getStatus());
    }

    @Test
    void policyThatExpiredLaterButWasInForceOnAccidentDate_isNotFailed() {
        ClaimAssessment a = engine.assess(base().policyStatus("EXPIRED").build());
        assertEquals(ClaimAssessment.PASSED, check(a, "pol_status").getStatus());
    }

    @Test
    void thirdPartyOnlyPolicy_doesNotCoverOwnDamage() {
        ClaimAssessment a = engine.assess(base().coverageType("third-party").build());
        assertEquals("Ineligible", a.getEligibility());
        assertEquals(ClaimAssessment.FAILED, check(a, "pol_coverage").getStatus());
    }

    @Test
    void descriptionDate_mismatchWithClaimDate_asksForConfirmation() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 12, 6)).build());
        Check d = check(a, "desc_date");
        assertEquals(ClaimAssessment.MANUAL_REVIEW, d.getStatus());
        assertTrue(d.getMessage().contains("05/12/2026") && d.getMessage().contains("06/12/2026"));
    }

    @Test
    void descriptionDate_ambiguousDayMonth_isNotGuessed() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 5, 12)).build());
        Check d = check(a, "desc_date");
        assertEquals(ClaimAssessment.MANUAL_REVIEW, d.getStatus());
        assertTrue(d.getMessage().contains("could mean"));
    }

    @Test
    void test2_keyboardSpamDescription_failsDescriptionCategory() {
        ClaimAssessment a = engine.assess(base().description("asdfghjkl qwerty zxcvbnm asdfgh jkl").build());
        assertEquals(ClaimAssessment.FAILED, check(a, "desc_readable").getStatus());
        assertEquals(ClaimAssessment.FAILED, category(a, "description").getStatus());
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void test5_registrationMismatchInDescription_warnsAndNeedsManualVerification() {
        String other = GOOD_DESCRIPTION.replace("GJ05AB1234", "GJ05AB9999");
        ClaimAssessment a = engine.assess(base().description(other).build());
        Check reg = check(a, "veh_reg_description");
        assertEquals(ClaimAssessment.WARNING, reg.getStatus());
        assertEquals("GJ05AB9999", reg.getExtractedValue());
        assertEquals("GJ05AB1234", reg.getPolicyValue());
        assertTrue(a.isRequiresManualReview());
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void registrationMismatchInPhoto_warns() {
        ClaimAssessment a = engine.assess(base().vision(vision(true, true, "MH12XY0001")).build());
        assertEquals(ClaimAssessment.WARNING, check(a, "veh_reg_photo").getStatus());
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void test6_correctVehiclePhoto_detectsVehicleAndDamage_butOnlyAsAiDetected() {
        ClaimAssessment a = engine.assess(base().build());
        assertEquals(ClaimAssessment.PASSED, check(a, "img_vehicle").getStatus());
        assertEquals(5, a.getDamageItems().size());
        assertTrue(a.getDamageItems().stream().allMatch(d -> "AI_DETECTED".equals(d.getVerification())));
        assertEquals("Front bumper", a.getDamageItems().get(0).getComponent());
    }

    @Test
    void lowConfidenceDamage_isMarkedUnclearNotVerified() {
        VisionAnalysisResponse v = vision(true, true, "GJ05AB1234");
        v.setDamageItems(List.of(item("Rear door", "rear", "dent", 30)));
        ClaimAssessment a = engine.assess(base().vision(v).build());
        assertEquals("UNCLEAR", a.getDamageItems().get(0).getVerification());
    }

    @Test
    void test7_nonVehiclePhoto_failsImageVerification() {
        ClaimAssessment a = engine.assess(base().vision(vision(false, true, null)).build());
        assertEquals(ClaimAssessment.FAILED, check(a, "img_vehicle").getStatus());
        assertTrue(a.getDamageItems().isEmpty());
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void test8_missingPhotographs_isIncompleteEvidence() {
        ClaimAssessment a = engine.assess(base().photoCount(0).vision(null).build());
        assertEquals(ClaimAssessment.WARNING, check(a, "img_present").getStatus());
        assertEquals(0, category(a, "photos").getScore());
        assertTrue(a.getMissingDocuments().contains("Accident photographs"));
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void photosInLocalMode_areNeverAnalysedAndCannotBeEligible() {
        ClaimAssessment a = engine.assess(base().mode("local").vision(null).build());
        assertFalse(a.getPhotos().isAnalysed());
        assertEquals(ClaimAssessment.MANUAL_REVIEW, check(a, "img_vehicle").getStatus());
        assertNotEquals("Eligible", a.getEligibility());
        assertTrue(a.getDamageItems().isEmpty());
    }

    @Test
    void test9_referenceRepairCalculation_is34500() {
        ClaimAssessment a = engine.assess(base().build());
        Calculation c = a.getCalculations().stream().filter(x -> x.getBasis().equals("AI_ESTIMATE")).findFirst().orElseThrow();
        assertEquals(37500, c.getGrossAmount());
        assertEquals(0, c.getDepreciationAmount(), "zero-depreciation add-on is included");
        assertEquals(3000, c.getTotalDeductible());
        assertEquals(34500, c.getPayable());
        assertTrue(c.isPreliminary());
        assertEquals(37500, a.getCosts().getAiEstimate());
    }

    @Test
    void withoutZeroDepreciation_estimatedDepreciationIsAppliedAndFlagged() {
        PolicyExtractionResult terms = documentTerms();
        terms.getCoverage().setAddOns(List.of("Roadside Assistance"));
        ClaimAssessment a = engine.assess(base().documentTerms(terms).build());
        Calculation c = a.getCalculations().get(0);
        assertTrue(c.getDepreciationAmount() > 0);
        assertTrue(c.getPayable() < 34500);
        assertTrue(c.getNotes().stream().anyMatch(n -> n.contains("depreciation")));
    }

    @Test
    void nonPayableComponentsAndIdvCap_areApplied() {
        ClaimAiAssessmentResult ai = aiResult();
        ai.getDamagePoints().get(2).setIsCovered(false);
        ai.getDamagePoints().get(2).setExclusionReason("Pre-existing damage");
        ClaimAssessment a = engine.assess(base().ai(ai).build());
        Calculation c = a.getCalculations().get(0);
        assertEquals(9500, c.getExcludedAmount());
        assertEquals(37500 - 9500 - 3000, c.getPayable());

        PolicyExtractionResult terms = documentTerms();
        terms.getCoverage().setInsuredDeclaredValue("20000");
        Calculation capped = engine.assess(base().documentTerms(terms).build()).getCalculations().get(0);
        assertEquals(20000, capped.getPayable());
    }

    @Test
    void unknownDeductibles_areReportedNotSilentlyAssumed() {
        ClaimAssessment a = engine.assess(base().documentTerms(null).build());
        Calculation c = a.getCalculations().get(0);
        assertFalse(c.isDeductibleComplete());
        assertTrue(c.getNotes().stream().anyMatch(n -> n.contains("Deductible not fully known")));
        assertEquals(ClaimAssessment.PENDING, check(a, "pol_terms").getStatus());
    }

    @Test
    void test12_aiEstimateAndGarageQuotation_areKeptSeparate() {
        ClaimAssessment a = engine.assess(base().garageQuotation(31000).garageQuotationNote("ABC Motors quote").build());
        assertEquals(37500, a.getCosts().getAiEstimate());
        assertEquals(31000, a.getCosts().getGarageQuotation());
        assertNull(a.getCosts().getSurveyorApproved());
        assertFalse(a.getCosts().getDifferences().isEmpty());
        assertTrue(a.getCosts().getDifferences().get(0).contains("garage quotation"));
        assertEquals(List.of("AI_ESTIMATE", "GARAGE_QUOTATION"), a.getCalculations().stream().map(Calculation::getBasis).toList());
        ClaimAssessment b = engine.assess(base().garageQuotation(31000).surveyorApproved(33000).build());
        assertEquals(List.of("AI_ESTIMATE", "GARAGE_QUOTATION", "SURVEYOR_APPROVED"), b.getCalculations().stream().map(Calculation::getBasis).toList());
        assertFalse(b.getCalculations().get(2).isPreliminary());
        assertEquals(37500, b.getCosts().getAiEstimate());
    }

    @Test
    void test11_unpaidInstalmentDueBeforeAccident_needsManualReview_notAutoFail() {
        List<PaymentFact> pays = List.of(
                new PaymentFact(1, 7000, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), "Paid"),
                new PaymentFact(2, 7000, LocalDate.of(2026, 12, 3), null, "Pending"));
        ClaimAssessment a = engine.assess(base().payments(pays).build());
        Check due = check(a, "pay_due");
        assertEquals(ClaimAssessment.MANUAL_REVIEW, due.getStatus());
        assertTrue(due.getMessage().contains("grace period"));
        assertTrue(a.getCriticalFailures().isEmpty(), "payment alone must not auto-reject");
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void instalmentDueAfterAccident_isNotHeldAgainstTheClaim() {
        ClaimAssessment a = engine.assess(base().build());
        assertEquals(ClaimAssessment.PASSED, check(a, "pay_due").getStatus());
    }

    @Test
    void instalmentPaidAfterAccident_countsAsUnpaidAtTheTime() {
        List<PaymentFact> pays = List.of(
                new PaymentFact(1, 7000, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10), "Paid"));
        ClaimAssessment a = engine.assess(base().payments(pays).build());
        assertEquals(ClaimAssessment.MANUAL_REVIEW, check(a, "pay_due").getStatus());
    }

    @Test
    void missingData_neverEarnsFullScore() {
        ClaimAssessment full = engine.assess(base().build());
        ClaimAssessment sparse = engine.assess(base().documentTerms(null).payments(List.of()).photoCount(0).vision(null).build());
        assertTrue(sparse.getEligibilityMatchScore() < full.getEligibilityMatchScore());
        assertEquals(ClaimAssessment.PENDING, check(sparse, "pay_schedule").getStatus());
        assertTrue(category(sparse, "payment").getScore() < 50);
    }

    @Test
    void criticalPolicyFailure_preventsEligible_evenWithPerfectEvidence() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2028, 1, 1)).build());
        assertEquals("Ineligible", a.getEligibility());
        assertTrue(a.getSummary().startsWith("Ineligible"));
    }

    @Test
    void blockingFailure_capsTheScore_butKeepsTheUncappedFigureVisible() {
        ClaimAssessment clean = engine.assess(base().build());
        assertNull(clean.getUncappedMatchScore());

        ClaimAssessment blocked = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12)).build());
        assertEquals(44, blocked.getEligibilityMatchScore());
        assertNotNull(blocked.getUncappedMatchScore());
        assertTrue(blocked.getUncappedMatchScore() > 44);
        assertEquals("Ineligible", blocked.getEligibility());
    }

    @Test
    void aWeakScoreIsNotRaisedByTheCap() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12))
                .description("asdfghjkl qwerty zxcvbnm asdfgh jkl").photoCount(0).vision(null).documentTerms(null).payments(List.of()).build());
        assertTrue(a.getEligibilityMatchScore() <= 44);
        if (a.getUncappedMatchScore() != null) {
            assertTrue(a.getUncappedMatchScore() > a.getEligibilityMatchScore());
        }
    }

    private ClaimAiAssessmentResult withCrossChecks(CrossCheck... checks) {
        ClaimAiAssessmentResult ai = aiResult();
        ai.setEstimatedAmount(37500);
        ai.setCrossChecks(List.of(checks));
        return ai;
    }

    private CrossCheck cc(String area, String verdict) {
        return CrossCheck.builder().area(area).verdict(verdict).reason("because " + area).build();
    }

    @Test
    void aiCrossCheck_agreeingWithTheRules_isAnExtraPassedCheck() {
        ClaimAssessment a = engine.assess(base().ai(withCrossChecks(
                cc("description", "OK"), cc("accident_date", "OK"), cc("policy_period", "OK"),
                cc("vehicle_identity", "OK"), cc("payments", "OK"), cc("cost_estimate", "OK"))).build());
        for (String area : List.of("description", "accident_date", "policy_period", "vehicle_identity", "payments", "cost_estimate")) {
            assertEquals(ClaimAssessment.PASSED, check(a, "ai_cross_" + area).getStatus(), area);
        }
        assertEquals("Eligible", a.getEligibility());
    }

    @Test
    void aiCrossCheck_findingAProblemTheRulesMissed_forcesManualReview() {
        ClaimAssessment a = engine.assess(base().ai(withCrossChecks(cc("vehicle_identity", "PROBLEM"))).build());
        Check c = check(a, "ai_cross_vehicle_identity");
        assertEquals(ClaimAssessment.MANUAL_REVIEW, c.getStatus());
        assertEquals("AI: PROBLEM", c.getExtractedValue());
        assertEquals("Rules: OK", c.getPolicyValue());
        assertTrue(a.isRequiresManualReview());
        assertNotEquals("Eligible", a.getEligibility());
    }

    @Test
    void aiCrossCheck_disagreeingWithAFailedRule_doesNotOverrideTheRule() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12))
                .ai(withCrossChecks(cc("policy_period", "OK"))).build());
        assertEquals(ClaimAssessment.WARNING, check(a, "ai_cross_policy_period").getStatus());
        assertEquals(ClaimAssessment.FAILED, check(a, "pol_period").getStatus());
        assertEquals("Ineligible", a.getEligibility());
    }

    @Test
    void aiCrossCheck_agreeingThatThereIsAProblem_isRecordedAsAgreement() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12))
                .ai(withCrossChecks(cc("policy_period", "PROBLEM"))).build());
        assertEquals(ClaimAssessment.PASSED, check(a, "ai_cross_policy_period").getStatus());
        assertEquals("Ineligible", a.getEligibility());
    }

    @Test
    void aiCrossCheck_accidentDateAgreement_isNotMixedUpWithThePolicyPeriodFailure() {
        ClaimAssessment a = engine.assess(base().accidentDate(LocalDate.of(2026, 11, 12))
                .description(GOOD_DESCRIPTION.replace("05/12/2026", "12/11/2026"))
                .ai(withCrossChecks(cc("accident_date", "OK"), cc("policy_period", "PROBLEM"))).build());
        assertEquals(ClaimAssessment.FAILED, check(a, "pol_period").getStatus());
        assertEquals(ClaimAssessment.PASSED, check(a, "ai_cross_accident_date").getStatus());
        assertEquals("Rules: OK", check(a, "ai_cross_accident_date").getPolicyValue());
    }

    @Test
    void aiCrossCheck_unsureAnswer_isAWarning_andUnknownAreasAreIgnored() {
        ClaimAssessment a = engine.assess(base().ai(withCrossChecks(cc("payments", "UNSURE"), cc("weather", "PROBLEM"))).build());
        assertEquals(ClaimAssessment.WARNING, check(a, "ai_cross_payments").getStatus());
        assertTrue(a.getCategories().stream().flatMap(c -> c.getChecks().stream()).noneMatch(k -> k.getId().contains("weather")));
    }

    @Test
    void aiCrossCheck_costEstimateThatDoesNotAddUp_isFlaggedAgainstTheRules() {
        ClaimAiAssessmentResult ai = withCrossChecks(cc("cost_estimate", "OK"));
        ai.setEstimatedAmount(20000);
        ClaimAssessment a = engine.assess(base().ai(ai).build());
        Check c = check(a, "ai_cross_cost_estimate");
        assertEquals(ClaimAssessment.WARNING, c.getStatus());
        assertEquals("Rules: PROBLEM", c.getPolicyValue());
    }

    @Test
    void aiCrossCheck_isSkippedInLocalMode() {
        ClaimAssessment a = engine.assess(base().mode("local").vision(null).ai(withCrossChecks(cc("description", "OK"))).build());
        assertTrue(a.getCategories().stream().flatMap(c -> c.getChecks().stream()).noneMatch(k -> k.getId().startsWith("ai_cross_")));
    }
}
