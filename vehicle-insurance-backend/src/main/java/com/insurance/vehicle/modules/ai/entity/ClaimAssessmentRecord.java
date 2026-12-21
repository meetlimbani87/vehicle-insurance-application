package com.insurance.vehicle.modules.ai.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "claim_assessments")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClaimAssessmentRecord {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "claim_id", columnDefinition = "uuid", nullable = false, unique = true)
    private UUID claimId;

    @Column(nullable = false, length = 10)
    private String mode;

    @Column(nullable = false, length = 30)
    private String eligibility;

    @Column(name = "match_score", nullable = false)
    private Integer matchScore;

    @Column(name = "assessment_json", nullable = false, columnDefinition = "TEXT")
    private String assessmentJson;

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
