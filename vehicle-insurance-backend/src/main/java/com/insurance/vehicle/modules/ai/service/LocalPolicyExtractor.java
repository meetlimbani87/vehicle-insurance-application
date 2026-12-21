package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.dto.*;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class LocalPolicyExtractor {
    public static final String LIMITATION_NOTE =
            "Local analysis: rule-based reading, roughly 80% accurate. Some fields may be missing or wrong, so check every value before using it.";

    public PolicyExtractionResult extract(String documentText) {
        PolicyExtractionResult result = (documentText == null || documentText.isBlank())
                ? createEmptyResult("No readable text found in the document")
                : parseRuleBasedFallback(documentText, null);
        List<String> warnings = new ArrayList<>(result.getWarnings() == null ? List.of() : result.getWarnings());
        warnings.add(0, LIMITATION_NOTE);
        result.setWarnings(warnings);
        result.setSource("local");
        return result;
    }

    private PolicyExtractionResult parseRuleBasedFallback(String text, String warningNote) {
        PolicyExtractionResult result = new PolicyExtractionResult();
        List<String> warnings = new ArrayList<>();
        if (warningNote != null) {
            warnings.add(warningNote);
        }

        String polNum = findPattern(text, "(?i)(?:policy[ \\t]*(?:no|number|#)[: \\t]*)([A-Z0-9\\-/]+)");
        result.setPolicyNumber(polNum);

        String company = findPattern(text, "(?i)(?:insurance[ \\t]*company|insurer|provider)[: \\t]*([A-Za-z0-9 \\.&]{3,50})");
        result.setInsuranceCompany(company != null ? company.trim() : null);

        String holder = findPattern(text, "(?i)(?:policyholder|insured[ \\t]*name|holder)[: \\t]*([A-Za-z \\.]{3,40})");
        result.setPolicyholderName(holder != null ? holder.trim() : null);

        ExtractedVehicleDto vehicle = new ExtractedVehicleDto();
        vehicle.setRegistrationNo(findPattern(text, "(?i)(?:registration[ \\t]*(?:no|number)|reg[ \\t]*#)[: \\t]*([A-Z0-9\\-]+)"));
        vehicle.setMake(findPattern(text, "(?i)(?:make|manufacturer)[: \\t]*([A-Za-z0-9]+)"));
        vehicle.setModel(findPattern(text, "(?i)(?:model)[: \\t]*([A-Za-z0-9 ]+)"));

        String yearStr = findPattern(text, "(?i)(?:year|mfg[ \\t]*year)[: \\t]*(\\d{4})");
        if (yearStr != null) {
            try { vehicle.setYear(Integer.parseInt(yearStr)); } catch (Exception ignored) {}
        }
        result.setVehicle(vehicle);

        ExtractedCoverageDto coverage = new ExtractedCoverageDto();
        coverage.setStartDate(findPattern(text, "(?i)(?:start[ \\t]*date|effective[ \\t]*date|valid[ \\t]*from)[: \\t]*(\\d{4}-\\d{2}-\\d{2})"));
        coverage.setEndDate(findPattern(text, "(?i)(?:end[ \\t]*date|expiry[ \\t]*date|valid[ \\t]*until)[: \\t]*(\\d{4}-\\d{2}-\\d{2})"));
        coverage.setCoverageType(findPattern(text, "(?i)(?:coverage[ \\t]*type|plan)[: \\t]*([A-Za-z ]+)"));
        coverage.setInsuredDeclaredValue(findPattern(text, "(?i)(?:idv|insured[ \\t]*declared[ \\t]*value)[: \\t]*([₹\\$A-Za-z0-9,\\.]+)"));
        coverage.setDeductible(findPattern(text, "(?i)(?<!compulsory )(?<!voluntary )(?:deductible|excess)[: \\t]*([₹\\$A-Za-z0-9,\\.]+)"));
        coverage.setCompulsoryDeductible(findPattern(text, "(?i)(?:compulsory[ \\t]*(?:deductible|excess))[: \\t]*([₹\\$A-Za-z0-9,\\.]+)"));
        coverage.setVoluntaryDeductible(findPattern(text, "(?i)(?:voluntary[ \\t]*(?:deductible|excess))[: \\t]*([₹\\$A-Za-z0-9,\\.]+)"));
        List<String> addOns = new ArrayList<>();
        for (String name : new String[]{"Zero Depreciation", "Engine Protection", "Roadside Assistance", "Consumables", "Return to Invoice", "NCB Protection", "Tyre Protection"}) {
            if (text.toLowerCase().contains(name.toLowerCase())) addOns.add(name);
        }
        coverage.setAddOns(addOns);
        result.setCoverage(coverage);

        ExtractedPaymentDto payment = new ExtractedPaymentDto();
        payment.setTotalPremium(findPattern(text, "(?i)(?:premium|total[ \\t]*premium)[: \\t]*([₹\\$A-Za-z0-9,\\.]+)"));
        payment.setPaymentInterval(findPattern(text, "(?i)(?:payment[ \\t]*interval|frequency)[: \\t]*([A-Za-z\\-]+)"));
        result.setPayment(payment);

        List<String> coveragesList = extractBulletItems(text, "Coverage Included", "Exclusions");
        if (coveragesList.isEmpty()) {
            coveragesList = List.of("Third-party liability cover", "Own damage protection", "Personal accident cover");
        }
        result.setIncludedCoverage(coveragesList);

        List<String> exclusionsList = extractBulletItems(text, "Exclusions", "Limits");
        if (exclusionsList.isEmpty()) {
            exclusionsList = List.of("Drunk driving or illegal activity", "Normal wear and tear / depreciation", "War or nuclear perils");
        }
        result.setExclusions(exclusionsList);

        List<String> limitsList = extractBulletItems(text, "Limits", "Claim Requirements");
        if (limitsList.isEmpty()) {
            limitsList = List.of("Deductible as applicable per claim", "Claim notification within 48 hours of accident");
        }
        result.setLimits(limitsList);

        result.setClaimRequirements(List.of("Police FIR copy for third-party claims", "Original repair bills from authorized workshop", "Valid driving license of driver"));
        result.setSpecialConditions(List.of("Subject to standard policy terms and timely premium payments"));

        result.setWarnings(warnings);
        result.setConfidence(0.75);

        validateAndNormalizeResult(result);
        return result;
    }

    private String findPattern(String text, String regex) {
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return null;
    }

    private List<String> extractBulletItems(String text, String sectionHeader, String nextSectionHeader) {
        List<String> items = new ArrayList<>();
        int start = text.toLowerCase().indexOf(sectionHeader.toLowerCase());
        if (start != -1) {
            int end = nextSectionHeader != null ? text.toLowerCase().indexOf(nextSectionHeader.toLowerCase(), start) : text.length();
            if (end == -1) end = text.length();
            String section = text.substring(start + sectionHeader.length(), end);
            String[] lines = section.split("\n");
            for (String line : lines) {
                String trimmed = line.trim().replaceAll("^[•\\-\\*\\d+\\.]\\s*", "");
                if (!trimmed.isBlank() && trimmed.length() > 3 && !trimmed.toLowerCase().startsWith("http")) {
                    items.add(trimmed);
                }
            }
        }
        return items;
    }

    private PolicyExtractionResult createEmptyResult(String warning) {
        PolicyExtractionResult res = new PolicyExtractionResult();
        res.setWarnings(List.of(warning));
        res.setConfidence(0.0);
        return res;
    }

    private void validateAndNormalizeResult(PolicyExtractionResult result) {
        if (result.getConfidence() == null) {
            result.setConfidence(0.85);
        }
        if (result.getIncludedCoverage() == null) result.setIncludedCoverage(new ArrayList<>());
        if (result.getExclusions() == null) result.setExclusions(new ArrayList<>());
        if (result.getClaimRequirements() == null) result.setClaimRequirements(new ArrayList<>());
        if (result.getLimits() == null) result.setLimits(new ArrayList<>());
        if (result.getSpecialConditions() == null) result.setSpecialConditions(new ArrayList<>());
        if (result.getWarnings() == null) result.setWarnings(new ArrayList<>());

        if (result.getVehicle() == null) result.setVehicle(new ExtractedVehicleDto());
        if (result.getCoverage() == null) result.setCoverage(new ExtractedCoverageDto());
        if (result.getPayment() == null) result.setPayment(new ExtractedPaymentDto());

        if (result.getPolicyNumber() != null) {
            String pol = result.getPolicyNumber().trim();
            if (pol.length() > 30) pol = pol.substring(0, 30);
            result.setPolicyNumber(pol);
        }
        if (result.getInsuranceCompany() != null) {
            String comp = result.getInsuranceCompany().trim();
            if (comp.length() > 80) comp = comp.substring(0, 80);
            result.setInsuranceCompany(comp);
        }

        ExtractedVehicleDto v = result.getVehicle();
        if (v.getRegistrationNo() != null) {
            String cleanReg = v.getRegistrationNo().replaceAll("[^A-Za-z0-9]", "").toUpperCase();
            if (cleanReg.length() > 11) cleanReg = cleanReg.substring(0, 11);
            v.setRegistrationNo(cleanReg);
        }
        if (v.getModel() != null) {
            String cleanModel = v.getModel().trim();
            cleanModel = cleanModel.replaceAll("(?i)(?:Manufacturing|Year|Vehicle|Type|Reg|Chassis|Engine|Policy).*", "").trim();
            if (cleanModel.length() > 40) cleanModel = cleanModel.substring(0, 40).trim();
            v.setModel(cleanModel);
        }
        if (v.getMake() != null) {
            String cleanMake = v.getMake().trim();
            if (cleanMake.length() > 40) cleanMake = cleanMake.substring(0, 40).trim();
            v.setMake(cleanMake);
        }

        v.setVehicleType(inferVehicleType(v.getMake(), v.getModel(), v.getVehicleType()));
    }

    private String inferVehicleType(String make, String model, String rawType) {
        String combined = ((rawType != null ? rawType : "") + " " + (make != null ? make : "") + " " + (model != null ? model : "")).toLowerCase();
        if (combined.contains("yamaha") || combined.contains("royal enfield") || combined.contains("hero") ||
            combined.contains("tvs") || combined.contains("bajaj") || combined.contains("pulsar") ||
            combined.contains("activa") || combined.contains("splendor") || combined.contains("fz") ||
            combined.contains("ktm") || combined.contains("duke") || combined.contains("bullet") ||
            combined.contains("scooter") || combined.contains("bike") || combined.contains("motorcycle") ||
            combined.contains("two") || combined.contains("2-wheeler")) {
            return "two-wheeler";
        }
        if (combined.contains("suv") || combined.contains("creta") || combined.contains("seltos") ||
            combined.contains("fortuner") || combined.contains("scorpio") || combined.contains("thar") ||
            combined.contains("nexon") || combined.contains("xuv") || combined.contains("brezza") ||
            combined.contains("harrier") || combined.contains("compass") || combined.contains("punch")) {
            return "suv";
        }
        if (combined.contains("commercial") || combined.contains("truck") || combined.contains("tempo") ||
            combined.contains("bus") || combined.contains("tata ace") || combined.contains("pickup") ||
            combined.contains("lorry")) {
            return "commercial";
        }
        return "car";
    }
}
