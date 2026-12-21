-- Three separate repair-cost values are kept apart and never overwrite each other:
--   claims.estimated_amount          = AI-generated estimate (existing column, unchanged meaning)
--   claims.garage_quotation_amount   = quotation entered by the claimant/garage
--   claims.surveyor_approved_amount  = final surveyor-approved repair cost (admin)
ALTER TABLE claims
    ADD COLUMN garage_quotation_amount  INTEGER,
    ADD COLUMN garage_quotation_note    VARCHAR(500),
    ADD COLUMN surveyor_approved_amount INTEGER,
    ADD COLUMN surveyor_approved_note   VARCHAR(500);

-- Latest structured assessment for a claim (checks, scores, damage items, cost breakdown),
-- stored as JSON so the dashboard shows exactly what the backend calculated.
CREATE TABLE claim_assessments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id        UUID NOT NULL REFERENCES claims(id) ON DELETE CASCADE,
    mode            VARCHAR(10)  NOT NULL, -- api | local
    eligibility     VARCHAR(30)  NOT NULL, -- Eligible | Needs Review | Ineligible
    match_score     INTEGER      NOT NULL, -- AI Eligibility Match Score, 0-100
    assessment_json TEXT         NOT NULL,
    created_at      TIMESTAMP NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP NOT NULL DEFAULT now(),

    CONSTRAINT uq_claim_assessments_claim UNIQUE (claim_id)
);
