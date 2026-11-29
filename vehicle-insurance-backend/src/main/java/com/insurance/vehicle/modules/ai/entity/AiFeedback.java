package com.insurance.vehicle.modules.ai.entity;

import com.insurance.vehicle.modules.claim.entity.Claim;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "ai_feedback")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiFeedback {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id", nullable = false, unique = true)
    private Claim claim;

    @Column(name = "admin_user_id", columnDefinition = "uuid")
    private UUID adminUserId;

    @Column(name = "ai_eligibility", nullable = false, length = 30)
    private String aiEligibility;

    @Column(name = "ai_probability")
    private Integer aiProbability;

    @Column(name = "ai_estimated_amount")
    private Integer aiEstimatedAmount;

    @Column(nullable = false, length = 20)
    private String decision;

    private Boolean agreed;

    @Column(name = "final_amount")
    private Integer finalAmount;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
