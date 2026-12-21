-- Records what a human admin decided on a claim that the AI had already assessed,
-- next to what the AI said. Admin review is the last resort (AI failed, or the user
-- asked for a manual check), so each row is a rare, deliberate signal.
-- One row per claim: a later re-decision updates the row instead of adding another,
-- so a single claim can never be counted twice.
CREATE TABLE ai_feedback (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id            UUID NOT NULL REFERENCES claims(id) ON DELETE CASCADE,
    admin_user_id       UUID REFERENCES users(id) ON DELETE SET NULL,
    ai_eligibility      VARCHAR(30) NOT NULL, -- Eligible | Needs Review | Ineligible
    ai_probability      INTEGER,              -- approval probability the AI flow produced, 0-100
    ai_estimated_amount INTEGER,
    decision            VARCHAR(20) NOT NULL, -- Approved | Rejected
    agreed              BOOLEAN,              -- true/false for Eligible/Ineligible; NULL for Needs Review (no clear AI verdict)
    final_amount        INTEGER,              -- actual settlement, filled in once recorded
    created_at          TIMESTAMP NOT NULL DEFAULT now(),
    updated_at          TIMESTAMP NOT NULL DEFAULT now(),

    CONSTRAINT uq_ai_feedback_claim UNIQUE (claim_id),
    CONSTRAINT chk_ai_feedback_decision CHECK (decision IN ('Approved', 'Rejected'))
);

CREATE INDEX idx_ai_feedback_updated_at ON ai_feedback (updated_at DESC);
