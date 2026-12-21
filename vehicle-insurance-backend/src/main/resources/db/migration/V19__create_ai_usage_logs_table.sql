-- One row per call made to the AI provider (OpenAI). Token counts come straight
-- from the provider's own `usage` block, so the admin dashboard shows real
-- consumption instead of a made-up number. Failed calls are logged too
-- (success = false, tokens = 0) so errors are visible.
CREATE TABLE ai_usage_logs (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    feature           VARCHAR(50)  NOT NULL, -- policy-extraction | claim-assessment | damage-vision | key-check
    provider          VARCHAR(50)  NOT NULL,
    model             VARCHAR(100) NOT NULL,
    prompt_tokens     INTEGER NOT NULL DEFAULT 0,
    completion_tokens INTEGER NOT NULL DEFAULT 0,
    total_tokens      INTEGER NOT NULL DEFAULT 0,
    success           BOOLEAN NOT NULL DEFAULT true,
    error_message     VARCHAR(500),
    duration_ms       INTEGER,
    -- rate-limit snapshot returned by the provider in response headers (nullable)
    limit_requests      INTEGER,
    remaining_requests  INTEGER,
    limit_tokens        INTEGER,
    remaining_tokens    INTEGER,
    reset_requests      VARCHAR(30),
    reset_tokens        VARCHAR(30),
    created_at        TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_ai_usage_logs_created_at ON ai_usage_logs (created_at DESC);
