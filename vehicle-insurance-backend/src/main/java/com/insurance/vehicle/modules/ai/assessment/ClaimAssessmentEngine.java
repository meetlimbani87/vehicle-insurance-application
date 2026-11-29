package com.insurance.vehicle.modules.ai.assessment;

import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.*;
import com.insurance.vehicle.modules.ai.dto.ClaimAiAssessmentResult;
import com.insurance.vehicle.modules.ai.dto.ClaimDamagePointDto;
import com.insurance.vehicle.modules.ai.dto.ExtractedCoverageDto;
import com.insurance.vehicle.modules.ai.dto.PolicyExtractionResult;
import com.insurance.vehicle.modules.ai.service.OpenAiDamageVisionClient.VisionAnalysisResponse;
import lombok.Builder;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.*;

@Component
public class ClaimAssessmentEngine {
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int BLOCKED_SCORE_CAP = 44;

    private final DescriptionAnalyzer descriptionAnalyzer;
    private final ClaimCalculator calculator;

    public ClaimAssessmentEngine(DescriptionAnalyzer descriptionAnalyzer, ClaimCalculator calculator) {
        this.descriptionAnalyzer = descriptionAnalyzer;
        this.calculator = calculator;
    }

    @Data
    @Builder
    public static class Input {
        private UUID claimId;
        private String mode;
        private String aiSourceLabel;
        private LocalDate accidentDate;
        private String description;
        private String claimRegistration, claimMake, claimModel;
        private int photoCount, documentCount;

        private String policyNumber;
        private LocalDate policyStart, policyEnd;
        private String policyStatus;
        private String coverageType;
        private String holderName;
        private String vehicleRegistration, vehicleMake, vehicleModel, vehicleYear, vehicleType;

        private PolicyExtractionResult documentTerms;
        private ClaimAiAssessmentResult ai;
        private VisionAnalysisResponse vision;

        @Builder.Default private List<PaymentFact> payments = new ArrayList<>();
        private Integer garageQuotation;
        private String garageQuotationNote;
        private Integer surveyorApproved;
        private String surveyorApprovedNote;
        private LocalDate today;
    }

    public record PaymentFact(int installmentNumber, int amount, LocalDate dueDate, LocalDate paidDate, String status) {}

    public ClaimAssessment assess(Input in) {
        boolean local = "local".equals(in.getMode());
        DescriptionAnalyzer.Result desc = descriptionAnalyzer.analyze(in.getDescription());

        PolicyFacts facts = PolicyFacts.from(in);
        List<String> critical = new ArrayList<>();
        List<String> manual = new ArrayList<>();

        List<CostComponent> components = costComponents(in.getAi());
        Integer aiEstimate = components.isEmpty()
                ? (in.getAi() != null ? in.getAi().getEstimatedAmount() : null)
                : components.stream().mapToInt(c -> c.getEstimatedCost() == null ? 0 : c.getEstimatedCost()).sum();

        Category descriptionCat = descriptionCategory(in, desc, local);
        Category photoCat = photoCategory(in, desc, local);
        Category policyCat = policyCategory(in, desc, facts, aiEstimate, critical);
        Category paymentCat = paymentCategory(in, critical);
        List<Category> cats = withCrossChecks(in, local, aiEstimate, List.of(descriptionCat, photoCat, policyCat, paymentCat));

        boolean anyFailed = false;
        double total = 0;
        for (Category c : cats) {
            total += c.getContribution();
            for (Check k : c.getChecks()) {
                if (FAILED.equals(k.getStatus())) anyFailed = true;
                if (MANUAL_REVIEW.equals(k.getStatus())) manual.add(k.getTitle() + ": " + k.getMessage());
                if (WARNING.equals(k.getStatus()) && (k.getId().startsWith("veh_") || k.getId().equals("pol_number"))) {
                    manual.add(k.getTitle() + ": " + k.getMessage());
                }
            }
        }
        int uncapped = (int) Math.round(total);
        int score = critical.isEmpty() ? uncapped : Math.min(uncapped, BLOCKED_SCORE_CAP);
        Integer uncappedForDisplay = score < uncapped ? uncapped : null;

        Costs costs = costs(in, aiEstimate, local);
        List<Calculation> calcs = calculations(in, components, aiEstimate, facts);

        String eligibility;
        if (!critical.isEmpty()) eligibility = "Ineligible";
        else if (score < 45) eligibility = "Ineligible";
        else if (anyFailed || !manual.isEmpty() || score < 75) eligibility = "Needs Review";
        else eligibility = "Eligible";

        boolean requiresManual = !manual.isEmpty() || !critical.isEmpty() || anyFailed || "Needs Review".equals(eligibility);
        String overall = !critical.isEmpty() || anyFailed ? FAILED
                : !manual.isEmpty() ? MANUAL_REVIEW
                : cats.stream().anyMatch(c -> WARNING.equals(c.getStatus()) || PENDING.equals(c.getStatus())) ? WARNING : PASSED;

        PhotoSummary photoSummary = photoSummary(in, local);
        List<DamageItem> items = damageItems(in);

        return ClaimAssessment.builder()
                .claimId(in.getClaimId() == null ? null : in.getClaimId().toString())
                .mode(local ? "local" : "api")
                .assessedAt(OffsetDateTime.now().toString())
                .eligibilityMatchScore(score)
                .uncappedMatchScore(uncappedForDisplay)
                .eligibility(eligibility)
                .overallStatus(overall)
                .requiresManualReview(requiresManual)
                .summary(summary(eligibility, score, critical, manual, anyFailed))
                .disclaimer("The AI Eligibility Match Score shows how closely the submitted evidence matches the policy requirements. "
                        + "It is not the probability that the claim will be approved. A surveyor makes the final decision.")
                .criticalFailures(critical)
                .manualReviewReasons(manual)
                .categories(cats)
                .damageItems(items)
                .photos(photoSummary)
                .description(descriptionInfo(desc))
                .policy(policyInfo(in, facts, critical))
                .costs(costs)
                .costComponents(components)
                .calculations(calcs)
                .missingDocuments(missingDocuments(in, local))
                .nextActions(nextActions(in, eligibility, critical, manual, local, costs))
                .surveyorQuestions(surveyorQuestions(in))
                .build();
    }

    public ClaimAssessment recalculateCosts(ClaimAssessment existing, Input in) {
        PolicyFacts facts = PolicyFacts.from(in);
        Integer aiEstimate = existing.getCosts() != null ? existing.getCosts().getAiEstimate() : null;
        existing.setCosts(costs(in, aiEstimate, "local".equals(in.getMode())));
        existing.setCalculations(calculations(in, existing.getCostComponents(), aiEstimate, facts));
        return existing;
    }

    private Category descriptionCategory(Input in, DescriptionAnalyzer.Result d, boolean local) {
        List<Check> checks = new ArrayList<>();
        String text = in.getDescription() == null ? "" : in.getDescription();

        boolean junk = d.keyboardSpam || d.numericSpam || d.repeatedChars || d.repeatedWords || d.unreadable;
        checks.add(chk("desc_readable", "Readable text", junk ? FAILED : PASSED,
                text.length() + " characters", null,
                junk ? String.join(" ", d.issues.stream().filter(s -> !s.startsWith("The description is too short")).toList())
                        : "The description reads as normal sentences.", 25));
        checks.add(chk("desc_length", "Enough detail", d.tooShort ? FAILED : PASSED,
                text.length() + " characters", "at least " + DescriptionAnalyzer.MIN_CHARS + " characters and " + DescriptionAnalyzer.MIN_WORDS + " words",
                d.tooShort ? "The description is too short to assess." : "The description is long enough to assess.", 15));
        checks.add(chk("desc_context", "Accident context", d.hasAccidentContext && !junk ? PASSED : FAILED,
                null, null,
                d.hasAccidentContext && !junk ? "The description says what kind of incident happened."
                        : "The description does not clearly say what kind of incident happened.", 20));
        checks.add(chk("desc_damage", "Damage described", d.describesDamage ? PASSED : WARNING, null, null,
                d.describesDamage ? "The description names damaged parts of the vehicle." : "No damaged parts are named in the description.", 15));

        LocalDate formDate = in.getAccidentDate();
        String formText = formDate == null ? null : formDate.format(DMY);
        String dStatus, dMsg;
        if (formDate == null) {
            dStatus = MANUAL_REVIEW;
            dMsg = "No accident date was entered. Ask the claimant for the accident date.";
        } else if (d.multipleDates) {
            dStatus = MANUAL_REVIEW;
            dMsg = "The description mentions more than one date, so the accident date cannot be read confidently. Ask the claimant to confirm.";
        } else if (d.extractedDate == null) {
            dStatus = WARNING;
            dMsg = "The description does not give a date. The date entered on the claim (" + formText + ") is used.";
        } else if (d.extractedDate.equals(formDate)) {
            dStatus = d.dateAmbiguous ? PASSED : VERIFIED;
            dMsg = d.dateAmbiguous
                    ? "The description date " + d.extractedDateText + " was read as day/month/year and matches the claim date."
                    : "The description date matches the date entered on the claim.";
        } else if (d.dateAmbiguous && swapped(d.extractedDate).equals(formDate)) {
            dStatus = MANUAL_REVIEW;
            dMsg = "The description date " + d.extractedDateText + " could mean " + d.extractedDate.format(DMY) + " (day/month) or "
                    + swapped(d.extractedDate).format(DMY) + " (month/day). The claim says " + formText + ". Ask the claimant to confirm.";
        } else {
            dStatus = MANUAL_REVIEW;
            dMsg = "The description says " + d.extractedDate.format(DMY) + " but the claim date is " + formText + ". Confirm the correct accident date.";
        }
        checks.add(chk("desc_date", "Accident date", dStatus,
                d.extractedDate != null ? d.extractedDate.format(DMY) : d.extractedDateText, formText, dMsg, 15));

        boolean hasTime = d.extractedTime != null, hasLoc = d.extractedLocation != null;
        checks.add(chk("desc_time_location", "Time and location", hasTime && hasLoc ? PASSED : WARNING,
                (hasTime ? d.extractedTime : "no time") + " / " + (hasLoc ? d.extractedLocation : "no place"), in.getAccidentDate() == null ? null : null,
                hasTime && hasLoc ? "A time and a place were found in the description."
                        : "The description is missing " + (!hasTime && !hasLoc ? "both the time and the place" : !hasTime ? "the time" : "the place") + " of the accident.", 10));

        if (!local && in.getAi() != null && in.getAi().getDescriptionReview() != null && in.getAi().getDescriptionReview().getConsistent() != null) {
            boolean ok = in.getAi().getDescriptionReview().getConsistent();
            List<String> concerns = in.getAi().getDescriptionReview().getConcerns();
            checks.add(chk("desc_ai_review", "AI consistency review", ok ? PASSED : WARNING, null, null,
                    ok ? "The AI found the description consistent with the claim and policy details."
                            : "The AI raised concerns: " + (concerns == null || concerns.isEmpty() ? "see details" : String.join("; ", concerns)), 10));
        }

        return category("description", "Incident Description", 40,
                "Each check below is weighted. Passed/Verified earns 100%, Warning 50%, Requires Manual Review 25%, Pending or Failed 0%.", checks);
    }

    private static final Map<String, String[]> CROSS_AREAS = Map.of(
            "description", new String[]{"description", "Description"},
            "accident_date", new String[]{"description", "Accident date"},
            "policy_period", new String[]{"policy", "Policy period"},
            "vehicle_identity", new String[]{"policy", "Vehicle identity"},
            "payments", new String[]{"payment", "Payments"},
            "cost_estimate", new String[]{"policy", "Cost estimate"});

    private List<Category> withCrossChecks(Input in, boolean local, Integer aiEstimate, List<Category> cats) {
        if (local || in.getAi() == null || in.getAi().getCrossChecks() == null || in.getAi().getCrossChecks().isEmpty()) {
            return cats;
        }
        Map<String, List<Check>> extras = new HashMap<>();
        for (var cc : in.getAi().getCrossChecks()) {
            String[] target = cc.getArea() == null ? null : CROSS_AREAS.get(cc.getArea().trim().toLowerCase(Locale.ROOT));
            if (target == null || cc.getVerdict() == null) continue;
            boolean rulesProblem = rulesFoundProblem(cc.getArea().trim().toLowerCase(Locale.ROOT), cats, in, aiEstimate);
            Check check = crossCheck(cc.getArea().trim().toLowerCase(Locale.ROOT), target[1], cc.getVerdict().trim().toUpperCase(Locale.ROOT), cc.getReason(), rulesProblem);
            extras.computeIfAbsent(target[0], k -> new ArrayList<>()).add(check);
        }
        List<Category> out = new ArrayList<>();
        for (Category c : cats) {
            List<Check> add = extras.get(c.getId());
            if (add == null) {
                out.add(c);
            } else {
                List<Check> all = new ArrayList<>(c.getChecks());
                all.addAll(add);
                out.add(category(c.getId(), c.getLabel(), c.getWeightPercent(), c.getMethod(), all));
            }
        }
        return out;
    }

    private Check crossCheck(String area, String label, String verdict, String reason, boolean rulesProblem) {
        String why = reason == null || reason.isBlank() ? "no reason given" : reason;
        String ai = "AI: " + verdict;
        String rules = "Rules: " + (rulesProblem ? "PROBLEM" : "OK");
        String id = "ai_cross_" + area;
        String title = "AI cross-check: " + label;
        return switch (verdict) {
            case "OK" -> rulesProblem
                    ? chk(id, title, WARNING, ai, rules, "The rules flagged this but the AI disagrees (" + why + "). The rules' finding stands; a person should confirm.", 5)
                    : chk(id, title, PASSED, ai, rules, "The AI independently agrees: " + why, 5);
            case "PROBLEM" -> rulesProblem
                    ? chk(id, title, PASSED, ai, rules, "The AI independently agrees with the rules' finding: " + why, 5)
                    : chk(id, title, MANUAL_REVIEW, ai, rules, "The AI found a possible problem the rules did not: " + why + " A person should check.", 5);
            default -> chk(id, title, WARNING, ai, rules, "The AI could not decide: " + why, 5);
        };
    }

    private boolean rulesFoundProblem(String area, List<Category> cats, Input in, Integer aiEstimate) {
        return switch (area) {
            case "description" -> anyStatus(cats, FAILED, "desc_readable", "desc_length", "desc_context");
            case "accident_date" -> anyStatus(cats, MANUAL_REVIEW, "desc_date") || anyStatus(cats, FAILED, "desc_date");
            case "policy_period" -> anyStatus(cats, FAILED, "pol_period", "pol_status") || anyStatus(cats, MANUAL_REVIEW, "pol_period");
            case "vehicle_identity" -> cats.stream().flatMap(c -> c.getChecks().stream())
                    .anyMatch(k -> k.getId().startsWith("veh_") && WARNING.equals(k.getStatus()));
            case "payments" -> anyStatus(cats, MANUAL_REVIEW, "pay_due") || anyStatus(cats, FAILED, "pay_due");
            case "cost_estimate" -> {
                Integer stated = in.getAi() == null ? null : in.getAi().getEstimatedAmount();
                yield stated != null && aiEstimate != null && stated > 0 && Math.abs(stated - aiEstimate) * 100 > stated;
            }
            default -> false;
        };
    }

    private boolean anyStatus(List<Category> cats, String status, String... ids) {
        Set<String> want = Set.of(ids);
        return cats.stream().flatMap(c -> c.getChecks().stream()).anyMatch(k -> want.contains(k.getId()) && status.equals(k.getStatus()));
    }

    private LocalDate swapped(LocalDate d) {
        try {
            return LocalDate.of(d.getYear(), d.getDayOfMonth(), d.getMonthValue());
        } catch (Exception e) {
            return d;
        }
    }

    private Category photoCategory(Input in, DescriptionAnalyzer.Result desc, boolean local) {
        List<Check> checks = new ArrayList<>();
        int n = in.getPhotoCount();
        VisionAnalysisResponse v = in.getVision();

        if (n == 0) {
            checks.add(chk("img_present", "Photographs attached", WARNING, "0 photos", "at least 1 clear photo",
                    "No accident photographs were uploaded, so the evidence is incomplete. Missing photographs earn no credit in this category.", 0));
            checks.add(chk("img_vehicle", "Image shows a vehicle", PENDING, null, null, "Cannot be checked without photographs.", 30));
            checks.add(chk("img_clear", "Image is clear enough", PENDING, null, null, "Cannot be checked without photographs.", 15));
            checks.add(chk("img_damage", "Damage visible", PENDING, null, null, "Cannot be checked without photographs.", 20));
            checks.add(chk("img_consistent", "Photos match the description", PENDING, null, null, "Cannot be checked without photographs.", 15));
        } else if (local || v == null || v.getPhotosAnalysed() <= 0) {
            String why = local ? "Local analysis does not examine photographs."
                    : "The photographs could not be analysed. Check that they uploaded correctly.";
            checks.add(chk("img_present", "Photographs attached", PASSED, n + " photo(s)", null, n + " photograph(s) attached.", 20));
            for (String[] row : new String[][]{{"img_vehicle", "Image shows a vehicle", "30"}, {"img_clear", "Image is clear enough", "15"},
                    {"img_damage", "Damage visible", "20"}, {"img_consistent", "Photos match the description", "15"}}) {
                checks.add(chk(row[0], row[1], MANUAL_REVIEW, null, null, why + " A person must look at the photographs.", Integer.parseInt(row[2])));
            }
        } else {
            checks.add(chk("img_present", "Photographs attached", PASSED, n + " photo(s)", null, n + " photograph(s) attached, " + v.getPhotosAnalysed() + " analysed.", 20));
            if (Boolean.FALSE.equals(v.getContainsVehicle())) {
                checks.add(chk("img_vehicle", "Image shows a vehicle", FAILED, "no motor vehicle detected", "a photo of the damaged vehicle",
                        "The uploaded image does not appear to show a motor vehicle." + note(v), 30));
            } else if (Boolean.TRUE.equals(v.getContainsVehicle())) {
                checks.add(chk("img_vehicle", "Image shows a vehicle", PASSED, label(v.getDetectedMake(), v.getDetectedModel(), "vehicle detected"), null,
                        "A motor vehicle is visible in the photographs.", 30));
            } else {
                checks.add(chk("img_vehicle", "Image shows a vehicle", MANUAL_REVIEW, null, null, "The AI could not tell whether a vehicle is shown." + note(v), 30));
            }
            if (Boolean.FALSE.equals(v.getImageClear())) {
                checks.add(chk("img_clear", "Image is clear enough", MANUAL_REVIEW, "unclear", "clear, well-lit photos",
                        "The image is too unclear for a reliable inspection. Ask for clearer photographs." + note(v), 15));
            } else if (Boolean.TRUE.equals(v.getImageClear())) {
                checks.add(chk("img_clear", "Image is clear enough", PASSED, "clear", null, "The photographs are clear enough to inspect.", 15));
            } else {
                checks.add(chk("img_clear", "Image is clear enough", PENDING, null, null, "Image clarity could not be judged.", 15));
            }
            int found = v.getDamageItems() == null ? 0 : v.getDamageItems().size();
            boolean vehicleOk = Boolean.TRUE.equals(v.getContainsVehicle());
            checks.add(chk("img_damage", "Damage visible", found > 0 ? PASSED : (vehicleOk ? WARNING : PENDING),
                    found + " damaged component(s) detected by AI", null,
                    found > 0 ? "The AI detected " + found + " damaged component(s). These are AI detections, not verified by a person."
                            : (vehicleOk ? "No visible damage could be detected in the photographs." : "Damage cannot be assessed because no vehicle was confirmed."), 20));
            checks.add(photoConsistency(v, in.getDescription()));
        }
        return category("photos", "Damage Photo Scan", 30,
                "Scored from whether photos exist, show a vehicle, are clear, show damage and match the description. Photos that are missing or not analysed earn no credit.", checks);
    }

    private Check photoConsistency(VisionAnalysisResponse v, String descriptionText) {
        List<DamageItem> items = v.getDamageItems() == null ? List.of() : v.getDamageItems();
        if (items.isEmpty()) {
            return chk("img_consistent", "Photos match the description", PENDING, null, null,
                    "No damage was detected to compare with the description.", 15);
        }
        List<String> described = descriptionAnalyzer.describedComponents(descriptionText);
        String detected = items.stream().map(i -> canonical(i.getComponent())).reduce("", (a, b) -> a + " " + b);
        String detectedList = items.stream().map(DamageItem::getComponent).filter(Objects::nonNull).reduce((a, b) -> a + ", " + b).orElse("");
        if (described.isEmpty()) {
            return chk("img_consistent", "Photos match the description", WARNING, detectedList, null,
                    "The description names no vehicle parts, so the detected damage could not be compared with it.", 15);
        }
        long hits = described.stream().filter(d -> detected.contains(canonical(d))).count();
        double ratio = hits * 1.0 / described.size();
        if (ratio >= 0.5) {
            return chk("img_consistent", "Photos match the description", PASSED, detectedList, String.join(", ", described),
                    "The detected damage overlaps with the parts named in the description (" + hits + " of " + described.size() + ").", 15);
        }
        return chk("img_consistent", "Photos match the description", WARNING, detectedList, String.join(", ", described),
                "Only " + hits + " of the " + described.size() + " parts named in the description were seen in the photographs. A person should compare them.", 15);
    }

    private String canonical(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replace("headlamp", "headlight").replace("hood", "bonnet")
                .replace("windscreen", "windshield").replace("grill", "grille").replace("grillee", "grille")
                .replace("tire", "tyre").replace("tail light", "taillight");
    }

    private record Period(String status, String message) {}

    private Period period(Input in) {
        LocalDate a = in.getAccidentDate(), s = in.getPolicyStart(), e = in.getPolicyEnd();
        if (a == null) return new Period(MANUAL_REVIEW, "The accident date is missing, so policy validity cannot be checked. Ask the claimant for it.");
        if (s == null || e == null) return new Period(MANUAL_REVIEW, "The policy start or end date is missing, so validity cannot be checked.");
        if (e.isBefore(s)) return new Period(MANUAL_REVIEW, "The policy dates are inconsistent (end " + e.format(DMY) + " is before start " + s.format(DMY) + ").");
        if (a.isBefore(s)) {
            return new Period(FAILED, "The policy had not started: cover begins on " + s.format(DMY) + " but the accident date is " + a.format(DMY) + ".");
        }
        if (a.isAfter(e)) {
            return new Period(FAILED, "The policy had expired: cover ended on " + e.format(DMY) + " but the accident date is " + a.format(DMY) + ".");
        }
        return new Period(PASSED, "The accident date " + a.format(DMY) + " is within the policy period " + s.format(DMY) + " to " + e.format(DMY) + ".");
    }

    private Category policyCategory(Input in, DescriptionAnalyzer.Result desc, PolicyFacts f, Integer aiEstimate, List<String> critical) {
        List<Check> checks = new ArrayList<>();
        Period p = period(in);
        String periodText = in.getPolicyStart() == null || in.getPolicyEnd() == null ? null
                : in.getPolicyStart().format(DMY) + " to " + in.getPolicyEnd().format(DMY);
        String accText = in.getAccidentDate() == null ? null : in.getAccidentDate().format(DMY);

        String st = in.getPolicyStatus() == null ? "" : in.getPolicyStatus().toUpperCase(Locale.ROOT);
        switch (st) {
            case "ACTIVE", "RENEWED" -> checks.add(chk("pol_status", "Policy status", PASSED, st, "Active", "The policy is active.", 20));
            case "EXPIRED" -> {
                if (PASSED.equals(p.status())) {
                    checks.add(chk("pol_status", "Policy status", PASSED, st, "In force on accident date",
                            "The policy has since expired, but it was in force on the accident date.", 20));
                } else {
                    checks.add(chk("pol_status", "Policy status", FAILED, st, "Active", "The policy is expired.", 20));
                    critical.add("The policy is expired.");
                }
            }
            case "CANCELLED" -> checks.add(chk("pol_status", "Policy status", MANUAL_REVIEW, st, "Active",
                    "The policy is cancelled. Confirm that the cancellation took effect after the accident date.", 20));
            case "PENDING" -> {
                checks.add(chk("pol_status", "Policy status", FAILED, st, "Active", "The policy is still pending and is not yet providing cover.", 20));
                critical.add("The policy is still pending and is not yet providing cover.");
            }
            default -> checks.add(chk("pol_status", "Policy status", MANUAL_REVIEW, in.getPolicyStatus(), "Active", "The policy status is not known.", 20));
        }

        checks.add(chk("pol_period", "Accident within policy period", p.status(), accText, periodText, p.message(), 25));
        if (FAILED.equals(p.status())) critical.add(p.message());

        String cov = in.getCoverageType() == null ? "" : in.getCoverageType().toLowerCase(Locale.ROOT);
        if (cov.contains("third")) {
            checks.add(chk("pol_coverage", "Coverage applies to own damage", FAILED, in.getCoverageType(), "comprehensive or own-damage",
                    "A third-party-only policy does not cover damage to the policyholder's own vehicle.", 10));
            critical.add("A third-party-only policy does not cover damage to the policyholder's own vehicle.");
        } else if (cov.contains("comprehensive") || cov.contains("own")) {
            checks.add(chk("pol_coverage", "Coverage applies to own damage", PASSED, in.getCoverageType(), "comprehensive or own-damage",
                    "The coverage type includes own damage.", 10));
        } else {
            checks.add(chk("pol_coverage", "Coverage applies to own damage", MANUAL_REVIEW, in.getCoverageType(), "comprehensive or own-damage",
                    "The coverage type is not recognised.", 10));
        }

        String policyReg = norm(in.getVehicleRegistration());
        addRegCheck(checks, "veh_reg_claim", "Registration on claim", in.getClaimRegistration(), in.getVehicleRegistration(), 10, true);
        if (desc != null && desc.extractedRegistration != null) {
            addRegCheck(checks, "veh_reg_description", "Registration in description", desc.extractedRegistration, in.getVehicleRegistration(), 5, true);
        }
        PolicyExtractionResult doc = in.getDocumentTerms();
        if (doc != null && doc.getVehicle() != null && doc.getVehicle().getRegistrationNo() != null && !doc.getVehicle().getRegistrationNo().isBlank()) {
            addRegCheck(checks, "veh_reg_document", "Registration in policy document", doc.getVehicle().getRegistrationNo(), in.getVehicleRegistration(), 5, true);
        }
        VisionAnalysisResponse v = in.getVision();
        if (v != null && v.getDetectedRegistration() != null && !v.getDetectedRegistration().isBlank()) {
            addRegCheck(checks, "veh_reg_photo", "Registration in photographs", v.getDetectedRegistration(), in.getVehicleRegistration(), 5, true);
        }
        String policyVeh = ((in.getVehicleMake() == null ? "" : in.getVehicleMake()) + " " + (in.getVehicleModel() == null ? "" : in.getVehicleModel())).trim();
        List<String> vehSources = new ArrayList<>();
        List<String> vehMismatch = new ArrayList<>();
        if (doc != null && doc.getVehicle() != null && (doc.getVehicle().getMake() != null || doc.getVehicle().getModel() != null)) {
            String docVeh = label(doc.getVehicle().getMake(), doc.getVehicle().getModel(), "");
            vehSources.add("document: " + docVeh);
            if (!sameVehicle(docVeh, policyVeh)) vehMismatch.add("policy document says " + docVeh);
        }
        if (v != null && Boolean.TRUE.equals(v.getContainsVehicle()) && (v.getDetectedMake() != null || v.getDetectedModel() != null)) {
            String photoVeh = label(v.getDetectedMake(), v.getDetectedModel(), "");
            vehSources.add("photo: " + photoVeh);
            if (!sameVehicle(photoVeh, policyVeh)) vehMismatch.add("photographs look like " + photoVeh);
        }
        if (!vehSources.isEmpty()) {
            checks.add(chk("veh_make_model", "Vehicle make and model", vehMismatch.isEmpty() ? PASSED : WARNING,
                    String.join("; ", vehSources), policyVeh,
                    vehMismatch.isEmpty() ? "The vehicle matches the policy." : "Possible mismatch: " + String.join("; ", vehMismatch) + ", but the policy vehicle is " + policyVeh + ".", 5));
        }

        if (doc == null) {
            checks.add(chk("pol_number", "Policy number", PENDING, null, in.getPolicyNumber(),
                    "The policy document has not been analysed, so the policy number could not be compared.", 5));
            checks.add(chk("pol_doc_dates", "Policy dates in document", PENDING, null, periodText, "The policy document has not been analysed.", 5));
        } else {
            String docNum = doc.getPolicyNumber();
            if (docNum == null || docNum.isBlank()) {
                checks.add(chk("pol_number", "Policy number", PENDING, null, in.getPolicyNumber(), "No policy number could be read from the document.", 5));
            } else if (norm(docNum).equals(norm(in.getPolicyNumber()))) {
                checks.add(chk("pol_number", "Policy number", VERIFIED, docNum, in.getPolicyNumber(), "The policy number matches (separators ignored).", 5));
            } else {
                checks.add(chk("pol_number", "Policy number", WARNING, docNum, in.getPolicyNumber(), "The policy number in the document does not match this policy.", 5));
            }
            ExtractedCoverageDto c = doc.getCoverage();
            String ds = c == null ? null : c.getStartDate(), de = c == null ? null : c.getEndDate();
            if (ds == null || de == null) {
                checks.add(chk("pol_doc_dates", "Policy dates in document", PENDING, null, periodText, "No policy dates could be read from the document.", 5));
            } else {
                boolean same = in.getPolicyStart() != null && in.getPolicyEnd() != null
                        && ds.equals(in.getPolicyStart().toString()) && de.equals(in.getPolicyEnd().toString());
                checks.add(chk("pol_doc_dates", "Policy dates in document", same ? VERIFIED : WARNING, ds + " to " + de, periodText,
                        same ? "The document dates match the policy." : "The dates in the document differ from the policy record.", 5));
            }
            if (doc.getPolicyholderName() != null && !doc.getPolicyholderName().isBlank()) {
                boolean same = namesMatch(doc.getPolicyholderName(), in.getHolderName());
                checks.add(chk("pol_holder", "Policyholder name", same ? PASSED : WARNING, doc.getPolicyholderName(), in.getHolderName(),
                        same ? "The policyholder name matches." : "The name in the policy document differs from the account holder's name.", 3));
            }
            if (doc.getVehicle() != null) {
                List<String> diffs = new ArrayList<>();
                if (doc.getVehicle().getYear() != null && in.getVehicleYear() != null && !String.valueOf(doc.getVehicle().getYear()).equals(in.getVehicleYear().trim())) {
                    diffs.add("year " + doc.getVehicle().getYear() + " vs " + in.getVehicleYear());
                }
                if (doc.getVehicle().getVehicleType() != null && in.getVehicleType() != null && !doc.getVehicle().getVehicleType().equalsIgnoreCase(in.getVehicleType())) {
                    diffs.add("type " + doc.getVehicle().getVehicleType() + " vs " + in.getVehicleType());
                }
                if (doc.getVehicle().getYear() != null || doc.getVehicle().getVehicleType() != null) {
                    checks.add(chk("pol_vehicle_attrs", "Vehicle year and type", diffs.isEmpty() ? PASSED : WARNING,
                            doc.getVehicle().getYear() + " / " + doc.getVehicle().getVehicleType(), in.getVehicleYear() + " / " + in.getVehicleType(),
                            diffs.isEmpty() ? "Manufacturing year and vehicle type match." : "Differences: " + String.join("; ", diffs), 2));
                }
            }
        }

        List<String> missing = new ArrayList<>();
        if (f.idv == null) missing.add("IDV");
        if (f.compulsory == null) missing.add("compulsory deductible");
        if (f.voluntary == null) missing.add("voluntary deductible");
        checks.add(chk("pol_terms", "IDV and deductibles known", missing.isEmpty() ? PASSED : PENDING,
                "IDV " + money(f.idv) + ", deductibles " + money(f.compulsory) + " + " + money(f.voluntary), null,
                missing.isEmpty() ? "IDV and both deductibles were read from the policy document."
                        : "Not found in the policy document: " + String.join(", ", missing) + ". Analyse the policy document or check the policy.", 5));

        if (f.idv != null && aiEstimate != null) {
            boolean within = aiEstimate <= f.idv;
            checks.add(chk("pol_within_idv", "Repair cost within IDV", within ? PASSED : WARNING, money(aiEstimate), "IDV " + money(f.idv),
                    within ? "The estimated repair cost is within the IDV." : "The estimated repair cost exceeds the IDV. This may be a total-loss case and needs a surveyor.", 5));
        }

        return category("policy", "Policy & Claims Cap", 20,
                "Scored from policy status, accident date inside the cover period, coverage type, vehicle identity, agreement with the policy document and the per-claim cap (IDV). A critical failure here makes the claim Ineligible.", checks);
    }

    private void addRegCheck(List<Check> checks, String id, String title, String found, String policyReg, int weight, boolean warnOnMismatch) {
        boolean same = norm(found).equals(norm(policyReg));
        checks.add(chk(id, title, same ? VERIFIED : WARNING, found, policyReg,
                same ? "The registration number matches the policy vehicle." : "The registration number does not match the policy vehicle. Verify the vehicle before proceeding.", weight));
    }

    private boolean sameVehicle(String a, String b) {
        String x = canonical(a).replaceAll("[^a-z0-9]", ""), y = canonical(b).replaceAll("[^a-z0-9]", "");
        if (x.isEmpty() || y.isEmpty()) return true;
        return x.contains(y) || y.contains(x);
    }

    private boolean namesMatch(String a, String b) {
        Set<String> x = tokens(a), y = tokens(b);
        if (x.isEmpty() || y.isEmpty()) return true;
        Set<String> common = new HashSet<>(x);
        common.retainAll(y);
        return !common.isEmpty();
    }

    private Set<String> tokens(String s) {
        Set<String> out = new HashSet<>();
        if (s != null) for (String t : s.toLowerCase().split("[^a-z]+")) if (t.length() > 1 && !t.matches("mr|mrs|ms|shri|smt")) out.add(t);
        return out;
    }

    private String money(Integer v) {
        return v == null ? "unknown" : "₹" + String.format("%,d", v);
    }

    private Category paymentCategory(Input in, List<String> critical) {
        List<Check> checks = new ArrayList<>();
        List<PaymentFact> ps = in.getPayments() == null ? List.of() : in.getPayments();
        LocalDate acc = in.getAccidentDate();
        LocalDate today = in.getToday() == null ? LocalDate.now() : in.getToday();

        if (ps.isEmpty()) {
            checks.add(chk("pay_schedule", "Premium schedule on record", PENDING, null, null, "No premium instalments are recorded for this policy.", 20));
            checks.add(chk("pay_due", "Instalments due before the accident were paid", PENDING, null, null, "There is no payment history to check.", 60));
            checks.add(chk("pay_now", "No instalments currently overdue", PENDING, null, null, "There is no payment history to check.", 20));
            return category("payment", "Premium Payment Logs", 10, paymentMethod(), checks);
        }

        checks.add(chk("pay_schedule", "Premium schedule on record", PASSED, ps.size() + " instalment(s)", null, "The policy has a premium schedule on record.", 20));

        List<PaymentFact> unpaidAtAccident = new ArrayList<>();
        List<PaymentFact> overdueNow = new ArrayList<>();
        for (PaymentFact p : ps) {
            boolean paid = "Paid".equalsIgnoreCase(p.status());
            boolean paidBeforeAccident = paid && p.paidDate() != null && acc != null && !p.paidDate().isAfter(acc);
            if (acc != null && p.dueDate() != null && !p.dueDate().isAfter(acc) && !paidBeforeAccident) unpaidAtAccident.add(p);
            if (!paid && p.dueDate() != null && p.dueDate().isBefore(today) && (acc == null || p.dueDate().isAfter(acc))) overdueNow.add(p);
        }

        if (unpaidAtAccident.isEmpty()) {
            long dueBefore = acc == null ? 0 : ps.stream().filter(p -> p.dueDate() != null && !p.dueDate().isAfter(acc)).count();
            checks.add(chk("pay_due", "Instalments due before the accident were paid", PASSED,
                    dueBefore + " due on or before the accident", null,
                    dueBefore == 0 ? "No instalment was due before the accident date." : "Every instalment due on or before the accident date had been paid.", 60));
        } else {
            String detail = String.join("; ", unpaidAtAccident.stream().map(p -> "instalment " + p.installmentNumber() + " (₹"
                    + String.format("%,d", p.amount()) + ", due " + p.dueDate().format(DMY) + (p.paidDate() != null ? ", paid " + p.paidDate().format(DMY) : ", unpaid") + ")").toList());
            checks.add(chk("pay_due", "Instalments due before the accident were paid", MANUAL_REVIEW, detail, null,
                    "Not paid by the accident date: " + detail + ". Whether cover continued depends on the policy's grace period and lapse terms, so check the policy.", 60));
        }

        if (overdueNow.isEmpty()) {
            checks.add(chk("pay_now", "No instalments currently overdue", PASSED, null, null, "No later instalment is overdue.", 20));
        } else {
            String detail = String.join("; ", overdueNow.stream().map(p -> "instalment " + p.installmentNumber() + " due " + p.dueDate().format(DMY)).toList());
            checks.add(chk("pay_now", "No instalments currently overdue", WARNING, detail, null,
                    "Overdue now (after the accident date): " + detail + ". This does not affect cover on the accident date but should be followed up.", 20));
        }
        return category("payment", "Premium Payment Logs", 10, paymentMethod(), checks);
    }

    private String paymentMethod() {
        return "Judged against the accident date, not today: instalments due before the accident must have been paid. Overdue instalments are not auto-failed because the policy's grace terms decide whether cover lapsed.";
    }

    private List<CostComponent> costComponents(ClaimAiAssessmentResult ai) {
        List<CostComponent> out = new ArrayList<>();
        if (ai == null || ai.getDamagePoints() == null) return out;
        for (ClaimDamagePointDto p : ai.getDamagePoints()) {
            if (p.getEstimatedRepairCost() == null) continue;
            out.add(CostComponent.builder()
                    .component(p.getArea()).materialType(p.getMaterialType())
                    .estimatedCost(p.getEstimatedRepairCost()).low(p.getCostLow()).high(p.getCostHigh())
                    .basis(p.getCostBasis() != null && !p.getCostBasis().isBlank() ? p.getCostBasis() : p.getDescription())
                    .covered(p.getIsCovered()).exclusionReason(p.getExclusionReason()).build());
        }
        return out;
    }

    private Costs costs(Input in, Integer aiEstimate, boolean local) {
        List<String> diffs = new ArrayList<>();
        Integer g = in.getGarageQuotation(), s = in.getSurveyorApproved();
        if (aiEstimate != null && g != null) diffs.add(compare("AI estimate", aiEstimate, "garage quotation", g));
        if (g != null && s != null) diffs.add(compare("Garage quotation", g, "surveyor-approved cost", s));
        if (aiEstimate != null && s != null) diffs.add(compare("AI estimate", aiEstimate, "surveyor-approved cost", s));
        String uncertainty = in.getAi() != null && in.getAi().getCostUncertainty() != null && !in.getAi().getCostUncertainty().isBlank()
                ? in.getAi().getCostUncertainty()
                : (local ? "Local estimates are rough fixed figures chosen from words in the description." : "AI estimates are indicative ranges, not workshop quotations, and can differ from real garage prices.");
        return Costs.builder()
                .aiEstimate(aiEstimate)
                .aiEstimateSource(aiEstimate == null ? null : (local ? "Local rule estimate" : "AI (" + (in.getAiSourceLabel() == null ? "model" : in.getAiSourceLabel()) + ")"))
                .uncertainty(uncertainty)
                .garageQuotation(g).garageQuotationNote(in.getGarageQuotationNote())
                .surveyorApproved(s).surveyorApprovedNote(in.getSurveyorApprovedNote())
                .differences(diffs).build();
    }

    private String compare(String aName, int a, String bName, int b) {
        int diff = b - a;
        if (diff == 0) return aName + " and " + bName + " are the same (" + money(a) + ").";
        double pct = a == 0 ? 0 : Math.abs(diff) * 100.0 / a;
        return aName + " " + money(a) + " is " + money(Math.abs(diff)) + (diff > 0 ? " lower" : " higher") + " than the " + bName + " " + money(b)
                + (a == 0 ? "." : String.format(" (%.0f%% %s).", pct, diff > 0 ? "lower" : "higher"));
    }

    private List<Calculation> calculations(Input in, List<CostComponent> comps, Integer aiEstimate, PolicyFacts f) {
        List<Calculation> out = new ArrayList<>();
        ClaimCalculator.Terms terms = f.terms();
        boolean local = "local".equals(in.getMode());
        if (comps != null && !comps.isEmpty()) {
            out.add(calculator.fromComponents("AI_ESTIMATE", local ? "Local estimate" : "AI estimate", comps, terms, true));
        } else if (aiEstimate != null && aiEstimate > 0) {
            out.add(calculator.fromLumpSum("AI_ESTIMATE", local ? "Local estimate" : "AI estimate", aiEstimate, terms, true));
        }
        if (in.getGarageQuotation() != null) out.add(calculator.fromLumpSum("GARAGE_QUOTATION", "Garage quotation", in.getGarageQuotation(), terms, true));
        if (in.getSurveyorApproved() != null) out.add(calculator.fromLumpSum("SURVEYOR_APPROVED", "Surveyor-approved cost", in.getSurveyorApproved(), terms, false));
        return out;
    }

    private PhotoSummary photoSummary(Input in, boolean local) {
        VisionAnalysisResponse v = in.getVision();
        boolean analysed = !local && v != null && v.getPhotosAnalysed() > 0;
        String note = in.getPhotoCount() == 0 ? "No photographs uploaded."
                : local ? "Photographs are not analysed in local mode."
                : !analysed ? "The photographs could not be analysed." : v.getNote();
        return PhotoSummary.builder().photoCount(in.getPhotoCount()).analysed(analysed)
                .containsVehicle(analysed ? v.getContainsVehicle() : null).imageClear(analysed ? v.getImageClear() : null)
                .detectedMake(analysed ? v.getDetectedMake() : null).detectedModel(analysed ? v.getDetectedModel() : null)
                .detectedRegistration(analysed ? v.getDetectedRegistration() : null)
                .consistencyScore(analysed ? v.getPhotoConsistencyScore() : null).note(note).build();
    }

    private List<DamageItem> damageItems(Input in) {
        List<DamageItem> out = new ArrayList<>();
        VisionAnalysisResponse v = in.getVision();
        if (v == null || v.getDamageItems() == null || "local".equals(in.getMode())) return out;
        for (DamageItem d : v.getDamageItems()) {
            String verification = d.getVerification() != null ? d.getVerification()
                    : (d.getConfidence() != null && d.getConfidence() < 50 ? "UNCLEAR" : "AI_DETECTED");
            out.add(DamageItem.builder().component(d.getComponent()).location(d.getLocation()).damageType(d.getDamageType())
                    .severity(d.getSeverity()).confidence(d.getConfidence()).description(d.getDescription()).verification(verification).build());
        }
        return out;
    }

    private DescriptionInfo descriptionInfo(DescriptionAnalyzer.Result d) {
        return DescriptionInfo.builder().valid(d.valid).status(d.status).issues(new ArrayList<>(d.issues))
                .extractedDate(d.extractedDate == null ? null : d.extractedDate.toString()).extractedDateText(d.extractedDateText)
                .dateAmbiguous(d.dateAmbiguous).extractedTime(d.extractedTime).extractedLocation(d.extractedLocation)
                .extractedRegistration(d.extractedRegistration).build();
    }

    private PolicyInfo policyInfo(Input in, PolicyFacts f, List<String> critical) {
        Period p = period(in);
        return PolicyInfo.builder().policyNumber(in.getPolicyNumber())
                .startDate(in.getPolicyStart() == null ? null : in.getPolicyStart().toString())
                .endDate(in.getPolicyEnd() == null ? null : in.getPolicyEnd().toString())
                .status(in.getPolicyStatus()).coverageType(in.getCoverageType())
                .idv(f.idv).compulsoryDeductible(f.compulsory).voluntaryDeductible(f.voluntary)
                .zeroDepreciation(f.zeroDep).addOns(f.addOns)
                .validityStatus(p.status()).validityMessage(p.message()).build();
    }

    private List<String> missingDocuments(Input in, boolean local) {
        List<String> m = new ArrayList<>();
        if (in.getPhotoCount() == 0) m.add("Accident photographs");
        if (in.getDocumentCount() == 0) m.add("Supporting documents (for example FIR, driving licence, RC)");
        if (in.getDocumentTerms() == null) m.add("Analysed policy document (upload the policy document and run its analysis)");
        return m;
    }

    private List<String> nextActions(Input in, String eligibility, List<String> critical, List<String> manual, boolean local, Costs costs) {
        List<String> a = new ArrayList<>();
        if (!critical.isEmpty()) a.add("Do not approve. Policy validity failed: " + critical.get(0) + " Explain this to the claimant.");
        if (in.getPhotoCount() == 0) a.add("Ask the claimant to upload clear photographs of every damaged area.");
        if (!manual.isEmpty() && critical.isEmpty()) a.add("Send this claim for manual review. Open the checks marked 'Requires Manual Review' or 'Warning' to see what to verify.");
        if (local) a.add("This used local analysis (about 80% accurate). Verify every result before relying on it.");
        if (costs.getGarageQuotation() == null) a.add("Ask for the garage repair quotation so it can be compared with the estimate.");
        if (costs.getSurveyorApproved() == null && critical.isEmpty()) a.add("A surveyor should inspect the vehicle and approve the final repair cost.");
        if ("Eligible".equals(eligibility)) a.add("Evidence matches the policy. Proceed to surveyor inspection; this is not an approval.");
        return a;
    }

    private List<SurveyorQuestion> surveyorQuestions(Input in) {
        List<SurveyorQuestion> out = new ArrayList<>();
        if (in.getAi() == null || in.getAi().getSurveyorQuestions() == null) return out;
        for (var q : in.getAi().getSurveyorQuestions()) {
            out.add(SurveyorQuestion.builder().question(q.getQuestion()).intent(q.getIntent())
                    .recommendedAnswer(q.getRecommendedAnswer())
                    .documentsToKeepReady(q.getDocumentsToKeepReady() == null ? new ArrayList<>() : q.getDocumentsToKeepReady()).build());
        }
        return out;
    }

    private String summary(String eligibility, int score, List<String> critical, List<String> manual, boolean anyFailed) {
        if (!critical.isEmpty()) return "Ineligible: " + critical.get(0);
        if ("Ineligible".equals(eligibility)) return "Ineligible: the evidence matches the policy requirements too weakly (score " + score + ").";
        if ("Needs Review".equals(eligibility)) {
            return "Needs manual review (match score " + score + "): "
                    + (anyFailed ? "one or more checks failed. " : "") + (manual.isEmpty() ? "the evidence is incomplete." : manual.size() + " item(s) need a person to verify.");
        }
        return "Evidence matches the policy requirements (match score " + score + "). A surveyor still decides the outcome.";
    }

    private String note(VisionAnalysisResponse v) {
        return v.getNote() == null || v.getNote().isBlank() ? "" : " AI note: " + v.getNote();
    }

    private String label(String make, String model, String fallback) {
        String s = ((make == null ? "" : make) + " " + (model == null ? "" : model)).trim();
        return s.isEmpty() ? fallback : s;
    }

    static Check chk(String id, String title, String status, String extracted, String policyValue, String message, int weight) {
        return Check.builder().id(id).title(title).status(status).extractedValue(extracted).policyValue(policyValue).message(message).weight(weight).build();
    }

    static double factor(String status) {
        return switch (status) {
            case VERIFIED, PASSED -> 1.0;
            case WARNING -> 0.5;
            case MANUAL_REVIEW -> 0.25;
            default -> 0.0;
        };
    }

    static Category category(String id, String label, int weightPercent, String method, List<Check> checks) {
        double earned = 0, possible = 0;
        for (Check c : checks) {
            earned += c.getWeight() * factor(c.getStatus());
            possible += c.getWeight();
        }
        int score = possible == 0 ? 0 : (int) Math.round(earned / possible * 100);
        String status;
        if (checks.stream().anyMatch(c -> FAILED.equals(c.getStatus()))) status = FAILED;
        else if (checks.stream().anyMatch(c -> MANUAL_REVIEW.equals(c.getStatus()))) status = MANUAL_REVIEW;
        else if (checks.stream().anyMatch(c -> WARNING.equals(c.getStatus()))) status = WARNING;
        else if (checks.stream().anyMatch(c -> PENDING.equals(c.getStatus()))) status = PENDING;
        else status = PASSED;
        List<String> problems = checks.stream().filter(c -> !PASSED.equals(c.getStatus()) && !VERIFIED.equals(c.getStatus()))
                .map(c -> c.getTitle() + ": " + c.getMessage()).toList();
        return Category.builder().id(id).label(label).weightPercent(weightPercent).score(score)
                .contribution(score * weightPercent / 100.0).status(status).method(method)
                .reason(problems.isEmpty() ? "All checks in this category passed." : String.join(" ", problems))
                .checks(checks).build();
    }

    static String norm(String s) {
        return s == null ? "" : s.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    public static Integer parseMoney(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.matches("(?i)(nil|none|na|n/a|0)")) return 0;
        String beforeDot = t.contains(".") && t.substring(t.indexOf('.') + 1).matches("\\D*0*\\D*.*") ? t.substring(0, t.indexOf('.')) : t;
        String digits = beforeDot.replaceAll("[^0-9]", "");
        if (digits.isEmpty() || digits.length() > 9) return null;
        return Integer.parseInt(digits);
    }

    static class PolicyFacts {
        Integer idv, compulsory, voluntary;
        Boolean zeroDep;
        List<String> addOns = new ArrayList<>();
        Integer vehicleAge;

        static PolicyFacts from(Input in) {
            PolicyFacts f = new PolicyFacts();
            PolicyExtractionResult doc = in.getDocumentTerms();
            if (doc != null) {
                ExtractedCoverageDto cov = doc.getCoverage();
                if (cov != null) {
                    f.idv = parseMoney(cov.getInsuredDeclaredValue());
                    f.compulsory = parseMoney(cov.getCompulsoryDeductible());
                    f.voluntary = parseMoney(cov.getVoluntaryDeductible());
                    if (cov.getAddOns() != null) f.addOns.addAll(cov.getAddOns());
                }
                StringBuilder all = new StringBuilder();
                f.addOns.forEach(a -> all.append(a).append(' '));
                if (doc.getIncludedCoverage() != null) doc.getIncludedCoverage().forEach(a -> all.append(a).append(' '));
                if (doc.getSpecialConditions() != null) doc.getSpecialConditions().forEach(a -> all.append(a).append(' '));
                String lower = all.toString().toLowerCase();
                if (lower.contains("zero dep") || lower.contains("zero-dep") || lower.contains("nil dep") || lower.contains("nil-dep")
                        || lower.contains("bumper to bumper") || lower.contains("bumper-to-bumper")) {
                    f.zeroDep = true;
                } else if (!f.addOns.isEmpty()) {
                    f.zeroDep = false;
                }
            }
            try {
                if (in.getVehicleYear() != null && in.getAccidentDate() != null) {
                    f.vehicleAge = Math.max(0, in.getAccidentDate().getYear() - Integer.parseInt(in.getVehicleYear().trim()));
                }
            } catch (NumberFormatException ignored) {
            }
            return f;
        }

        ClaimCalculator.Terms terms() {
            return new ClaimCalculator.Terms(idv, compulsory, voluntary, zeroDep, vehicleAge);
        }
    }
}
