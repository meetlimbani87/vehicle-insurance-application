package com.insurance.vehicle.modules.ai.assessment;

import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.Calculation;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.CostComponent;
import com.insurance.vehicle.modules.ai.assessment.ClaimAssessment.Line;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class ClaimCalculator {
    public record Terms(Integer idv, Integer compulsoryDeductible, Integer voluntaryDeductible,
                        Boolean zeroDepreciation, Integer vehicleAgeYears) {}

    public Calculation fromComponents(String basis, String label, List<CostComponent> components, Terms terms, boolean preliminary) {
        List<Line> lines = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        int gross = 0, excluded = 0, depreciation = 0;

        for (CostComponent c : components) {
            int cost = c.getEstimatedCost() == null ? 0 : c.getEstimatedCost();
            gross += cost;
            boolean covered = c.getCovered() == null || c.getCovered();
            if (!covered) {
                excluded += cost;
                lines.add(new Line(c.getComponent() + " (not payable)", -cost,
                        c.getExclusionReason() != null ? c.getExclusionReason() : "Excluded by the policy"));
            } else {
                lines.add(new Line(c.getComponent(), cost, c.getBasis()));
            }
        }

        boolean zeroDep = Boolean.TRUE.equals(terms.zeroDepreciation());
        if (zeroDep) {
            notes.add("Zero-depreciation add-on is included, so no depreciation is deducted from parts.");
        } else {
            for (CostComponent c : components) {
                boolean covered = c.getCovered() == null || c.getCovered();
                if (!covered || c.getEstimatedCost() == null) continue;
                int rate = depreciationPercent(c.getMaterialType(), terms.vehicleAgeYears());
                if (rate > 0) {
                    int amt = Math.round(c.getEstimatedCost() * rate / 100f);
                    depreciation += amt;
                    lines.add(new Line("Depreciation on " + c.getComponent() + " (" + rate + "%)", -amt, "Estimated standard rate"));
                }
            }
            notes.add(terms.zeroDepreciation() == null
                    ? "Zero-depreciation cover is not confirmed, so an ESTIMATED standard depreciation was applied to parts. The surveyor decides the final rate."
                    : "The policy does not include zero depreciation, so an estimated standard depreciation was applied to parts.");
        }
        return finish(basis, label, gross, excluded, depreciation, terms, lines, notes, preliminary);
    }

    public Calculation fromLumpSum(String basis, String label, int amount, Terms terms, boolean preliminary) {
        List<Line> lines = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        lines.add(new Line(label, amount, null));
        notes.add("This figure has no component breakdown, so exclusions and depreciation could not be worked out. Only deductibles and the IDV limit were applied.");
        return finish(basis, label, amount, 0, 0, terms, lines, notes, preliminary);
    }

    private Calculation finish(String basis, String label, int gross, int excluded, int depreciation, Terms terms,
                               List<Line> lines, List<String> notes, boolean preliminary) {
        Integer comp = terms.compulsoryDeductible();
        Integer vol = terms.voluntaryDeductible();
        boolean complete = comp != null && vol != null;
        int deductible = (comp == null ? 0 : comp) + (vol == null ? 0 : vol);

        if (comp != null) lines.add(new Line("Compulsory deductible", -comp, null));
        if (vol != null) lines.add(new Line("Voluntary deductible", -vol, null));
        if (!complete) {
            notes.add("Deductible not fully known (" + (comp == null ? "compulsory " : "") + (vol == null ? "voluntary " : "")
                    + "missing), so the amount below may be higher than the real payable. Verify against the policy.");
        }

        long payable = (long) gross - excluded - depreciation - deductible;
        if (payable < 0) payable = 0;
        if (terms.idv() != null && payable > terms.idv()) {
            payable = terms.idv();
            lines.add(new Line("Limited to IDV", null, "Payable cannot exceed the insured declared value"));
            notes.add("The payable amount was capped at the IDV.");
        }

        return Calculation.builder()
                .basis(basis).label(label)
                .grossAmount(gross).excludedAmount(excluded).depreciationAmount(depreciation)
                .compulsoryDeductible(comp).voluntaryDeductible(vol)
                .totalDeductible(complete || comp != null || vol != null ? deductible : null)
                .deductibleComplete(complete)
                .idvCap(terms.idv())
                .payable((int) payable)
                .preliminary(preliminary)
                .lines(lines).notes(notes)
                .build();
    }

    static int depreciationPercent(String material, Integer ageYears) {
        String m = material == null ? "" : material.toLowerCase(Locale.ROOT);
        return switch (m) {
            case "plastic", "rubber", "nylon" -> 50;
            case "fibre", "fiber", "fibreglass" -> 30;
            case "metal" -> metalByAge(ageYears);
            default -> 0;
        };
    }

    private static int metalByAge(Integer age) {
        if (age == null) return 0;
        if (age < 1) return 5;
        if (age < 2) return 10;
        if (age < 3) return 15;
        if (age < 4) return 25;
        if (age < 5) return 35;
        if (age < 10) return 40;
        return 50;
    }
}
