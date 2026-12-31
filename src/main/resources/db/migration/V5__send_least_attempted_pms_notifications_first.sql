-- The relay now sends the least attempted notifications first, then the oldest: notifications the PMS keeps refusing
-- no longer fill every batch and hold the new ones back
DROP INDEX idx_pms_notification_pending;
CREATE INDEX idx_pms_notification_pending ON pms_notification (attempts, id) WHERE sent_at IS NULL;
