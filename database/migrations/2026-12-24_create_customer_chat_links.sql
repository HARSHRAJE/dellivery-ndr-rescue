CREATE TABLE IF NOT EXISTS customer_chat_links (
    id UUID PRIMARY KEY,
    conversation_id BIGINT NOT NULL UNIQUE
        REFERENCES conversations (id),
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS notification_outbox (
    id UUID PRIMARY KEY,
    customer_chat_link_id UUID NOT NULL UNIQUE
        REFERENCES customer_chat_links (id),
    encrypted_payload TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE,
    last_error TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    delivered_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX IF NOT EXISTS ix_notification_outbox_pending
    ON notification_outbox (status, next_attempt_at, created_at);
