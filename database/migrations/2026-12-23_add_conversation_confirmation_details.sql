ALTER TABLE conversations
    ADD COLUMN IF NOT EXISTS pending_action VARCHAR(40);

ALTER TABLE conversations
    ALTER COLUMN pending_action TYPE VARCHAR(40);

ALTER TABLE conversations
    ADD COLUMN IF NOT EXISTS pending_action_details TEXT;
