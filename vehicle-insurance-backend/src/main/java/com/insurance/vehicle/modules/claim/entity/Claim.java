package com.insurance.vehicle.modules.claim.entity;

import com.insurance.vehicle.modules.policy.entity.Policy;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "claims")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Claim {
    @Id
    @GeneratedValue
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "claim_number", nullable = false, unique = true, length = 50)
    private String claimNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id", nullable = false)
    private Policy policy;

    @Column(name = "accident_date", nullable = false)
    private LocalDate accidentDate;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "estimated_amount")
    private Integer estimatedAmount;

    @Column(name = "actual_amount")
    private Integer actualAmount;

    @Column(name = "garage_quotation_amount")
    private Integer garageQuotationAmount;

    @Column(name = "garage_quotation_note", length = 500)
    private String garageQuotationNote;

    @Column(name = "surveyor_approved_amount")
    private Integer surveyorApprovedAmount;

    @Column(name = "surveyor_approved_note", length = 500)
    private String surveyorApprovedNote;

    @Column(name = "filed_date", nullable = false)
    private LocalDate filedDate;

    @Column(name = "vehicle_make", nullable = false, length = 100)
    private String vehicleMake;

    @Column(name = "vehicle_model", nullable = false, length = 100)
    private String vehicleModel;

    @Column(name = "registration_no", nullable = false, length = 20)
    private String registrationNo;

    @Column(name = "damage_eligibility", length = 30)
    private String damageEligibility;

    @Column(name = "ai_confidence")
    private Integer aiConfidence;

    @OneToMany(mappedBy = "claim", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ClaimDamagePoint> damagePoints = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "claim_notes", joinColumns = @JoinColumn(name = "claim_id"))
    @Column(name = "note", columnDefinition = "TEXT")
    @OrderColumn(name = "position")
    @Builder.Default
    private List<String> notes = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "claim_photos", joinColumns = @JoinColumn(name = "claim_id"))
    @Column(name = "photo_url", length = 500)
    @OrderColumn(name = "position")
    @Builder.Default
    private List<String> photos = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "claim_documents", joinColumns = @JoinColumn(name = "claim_id"))
    @Column(name = "document_url", length = 500)
    @OrderColumn(name = "position")
    @Builder.Default
    private List<String> documents = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = "Filed";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
