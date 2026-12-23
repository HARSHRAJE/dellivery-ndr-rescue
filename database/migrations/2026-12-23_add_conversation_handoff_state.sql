ALTER TABLE conversations
    ADD COLUMN IF NOT EXISTS state_before_human_handoff VARCHAR(32);
