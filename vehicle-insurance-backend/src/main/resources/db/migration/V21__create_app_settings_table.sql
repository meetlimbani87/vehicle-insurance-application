-- Small key/value store for non-secret app settings that must survive a restart
-- (currently: ai.mode = api | local). Never put secrets (API keys) here.
CREATE TABLE app_settings (
    setting_key   VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(500) NOT NULL,
    updated_at    TIMESTAMP NOT NULL DEFAULT now()
);
