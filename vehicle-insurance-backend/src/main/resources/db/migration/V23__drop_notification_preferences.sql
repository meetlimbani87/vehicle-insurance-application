-- The Notification Preferences feature was removed (UI, API and code). Nothing ever read these
-- three flags to decide whether to send a notification, so dropping them changes no behaviour.
-- Added as a NEW version: V16 (which created them) is already applied and is never edited.
ALTER TABLE users
    DROP COLUMN IF EXISTS email_notifications,
    DROP COLUMN IF EXISTS sms_notifications,
    DROP COLUMN IF EXISTS in_app_notifications;
