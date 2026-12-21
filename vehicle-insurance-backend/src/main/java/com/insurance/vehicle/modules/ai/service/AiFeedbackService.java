package com.insurance.vehicle.modules.ai.service;

import com.insurance.vehicle.modules.ai.entity.AiFeedback;
import com.insurance.vehicle.modules.ai.repository.AiFeedbackRepository;
import com.insurance.vehicle.modules.claim.entity.Claim;
import com.insurance.vehicle.modules.user.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AiFeedbackService {
    static final int WINDOW = 50;
    static final int MIN_SAMPLES = 10;
    static final int SHRINK_K = 30;
    static final double MAX_ADJUSTMENT = 0.10;
    static final int PROMPT_EXAMPLES = 3;
    static final int EXAMPLE_TEXT_LIMIT = 160;

    private final AiFeedbackRepository repository;

    public AiFeedbackService(AiFeedbackRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void recordDecision(Claim claim, User admin, String decision) {
        if (claim.getDamageEligibility() == null) return;
        if (!"Approved".equals(decision) && !"Rejected".equals(decision)) return;

        String eligibility = claim.getDamageEligibility();
        Boolean agreed = switch (eligibility) {
            case "Eligible" -> "Approved".equals(decision);
            case "Ineligible" -> "Rejected".equals(decision);
            default -> null;
        };

        AiFeedback row = repository.findByClaimId(claim.getId()).orElseGet(() -> AiFeedback.builder().claim(claim).build());
        row.setAdminUserId(admin != null ? admin.getId() : null);
        row.setAiEligibility(eligibility);
        row.setAiProbability(claim.getAiConfidence());
        row.setAiEstimatedAmount(claim.getEstimatedAmount());
        row.setDecision(decision);
        row.setAgreed(agreed);
        repository.save(row);
    }

    @Transactional
    public void recordSettlement(Claim claim) {
        repository.findByClaimId(claim.getId()).ifPresent(row -> {
            row.setFinalAmount(claim.getActualAmount());
            repository.save(row);
        });
    }

    @Transactional(readOnly = true)
    public String buildPromptContext(Claim current) {
        List<AiFeedback> recent = repository.findAllByOrderByUpdatedAtDesc(Pageable.ofSize(WINDOW)).stream()
                .filter(f -> !f.getClaim().getId().equals(current.getId()))
                .toList();

        List<AiFeedback> clear = recent.stream().filter(f -> f.getAgreed() != null).toList();
        if (clear.size() < MIN_SAMPLES) return null;

        long agreed = clear.stream().filter(AiFeedback::getAgreed).count();
        StringBuilder sb = new StringBuilder();
        sb.append("REVIEWER FEEDBACK (weak background context only):\n");
        sb.append("Human reviewers agreed with the AI verdict on ").append(agreed).append(" of the last ")
          .append(clear.size()).append(" manually reviewed claims.\n");

        List<AiFeedback> disagreements = clear.stream().filter(f -> !f.getAgreed()).limit(PROMPT_EXAMPLES).toList();
        if (!disagreements.isEmpty()) {
            sb.append("Most recent disagreements:\n");
            for (AiFeedback f : disagreements) {
                String desc = f.getClaim().getDescription() == null ? "" : f.getClaim().getDescription().trim();
                if (desc.length() > EXAMPLE_TEXT_LIMIT) desc = desc.substring(0, EXAMPLE_TEXT_LIMIT) + "...";
                sb.append("- Claim \"").append(desc).append("\": AI said ").append(f.getAiEligibility())
                  .append(", reviewer ").append(f.getDecision().toLowerCase()).append(".\n");
            }
        }
        sb.append("Judge THIS claim on its own evidence and the policy terms. Do not change your verdict only ")
          .append("because of past reviewer decisions; at most be slightly more careful on borderline cases.\n\n");
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public double calibrate(double probability, String eligibility) {
        if ("Ineligible".equalsIgnoreCase(eligibility)) return probability;

        List<AiFeedback> rows = repository.findAllByOrderByUpdatedAtDesc(Pageable.ofSize(WINDOW)).stream()
                .filter(f -> f.getAiProbability() != null)
                .toList();
        int n = rows.size();
        if (n < MIN_SAMPLES) return probability;

        double humanApproveRate = rows.stream().filter(f -> "Approved".equals(f.getDecision())).count() / (double) n;
        double aiMean = rows.stream().mapToInt(AiFeedback::getAiProbability).average().orElse(0) / 100.0;

        double weight = n / (double) (n + SHRINK_K);
        double adjustment = clamp(weight * (humanApproveRate - aiMean), -MAX_ADJUSTMENT, MAX_ADJUSTMENT);
        return clamp(probability + adjustment, 0.02, 0.98);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
