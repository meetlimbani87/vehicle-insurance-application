package com.insurance.vehicle.modules.ai;

import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.ai.service.LocalPolicyExtractor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LocalPolicyExtractorTest {

    private final LocalPolicyExtractor extractor = new LocalPolicyExtractor();

    private static final String DOCUMENT = String.join("\n",
            "Insurance Company: SecureShield General Insurance Co. Ltd.",
            "Policy Number: SSG/MOT/2026/0048213",
            "Policyholder: Rahul Mehta",
            "Registration Number: GJ05AB1234",
            "Make: Hyundai",
            "Model: Creta SX",
            "Year: 2022",
            "Coverage Type: Comprehensive",
            "Start Date: 2026-12-01",
            "End Date: 2027-12-01",
            "IDV: ₹6,80,000",
            "Compulsory Deductible: ₹2,000",
            "Voluntary Deductible: ₹1,000",
            "Premium: ₹27,000",
            "Payment Interval: quarterly",
            "Add-ons: Zero Depreciation, Roadside Assistance");

    @Test
    void eachValueStopsAtTheEndOfItsLine() {
        PolicyExtractionResult r = extractor.extract(DOCUMENT);
        assertEquals("SecureShield General Insurance Co. Ltd.", r.getInsuranceCompany());
        assertEquals("Rahul Mehta", r.getPolicyholderName());
        assertEquals("Creta SX", r.getVehicle().getModel());
        assertEquals("Comprehensive", r.getCoverage().getCoverageType());
    }

    @Test
    void policyNumbersKeepTheirSlashes() {
        assertEquals("SSG/MOT/2026/0048213", extractor.extract(DOCUMENT).getPolicyNumber());
    }

    @Test
    void readsDatesMoneyAndTheTwoDeductiblesSeparately() {
        PolicyExtractionResult r = extractor.extract(DOCUMENT);
        assertEquals("2026-12-01", r.getCoverage().getStartDate());
        assertEquals("2027-12-01", r.getCoverage().getEndDate());
        assertEquals("₹6,80,000", r.getCoverage().getInsuredDeclaredValue());
        assertEquals("₹2,000", r.getCoverage().getCompulsoryDeductible());
        assertEquals("₹1,000", r.getCoverage().getVoluntaryDeductible());
        assertEquals("quarterly", r.getPayment().getPaymentInterval());
        assertEquals("GJ05AB1234", r.getVehicle().getRegistrationNo());
        assertEquals(2022, r.getVehicle().getYear());
    }

    @Test
    void theGenericDeductibleDoesNotPickUpTheCompulsoryOrVoluntaryOne() {
        assertNull(extractor.extract(DOCUMENT).getCoverage().getDeductible());
        assertEquals("₹5,000", extractor.extract("Deductible: ₹5,000").getCoverage().getDeductible());
    }

    @Test
    void detectsKnownAddOns() {
        assertTrue(extractor.extract(DOCUMENT).getCoverage().getAddOns().containsAll(java.util.List.of("Zero Depreciation", "Roadside Assistance")));
        assertTrue(extractor.extract("nothing relevant here").getCoverage().getAddOns().isEmpty());
    }

    @Test
    void aValueOnTheNextLineIsNotMistakenForTheValue() {
        PolicyExtractionResult r = extractor.extract("Policyholder:\nRegistration Number: GJ05AB1234");
        assertNotEquals("Registration Number", r.getPolicyholderName());
    }

    @Test
    void everyResultCarriesTheAccuracyWarning() {
        PolicyExtractionResult r = extractor.extract(DOCUMENT);
        assertEquals("local", r.getSource());
        assertTrue(r.getWarnings().get(0).contains("80%"));
    }
}
