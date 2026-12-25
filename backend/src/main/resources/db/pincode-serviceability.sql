BEGIN;

CREATE TABLE IF NOT EXISTS pincode_serviceability (
    id BIGSERIAL PRIMARY KEY,
    pincode VARCHAR(6) NOT NULL,
    carrier_code VARCHAR(50) NOT NULL,
    serviceable BOOLEAN NOT NULL,
    cod_available BOOLEAN NOT NULL DEFAULT FALSE,
    prepaid_available BOOLEAN NOT NULL DEFAULT FALSE,
    source VARCHAR(30) NOT NULL DEFAULT 'DEMO_SEED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_pincode_carrier UNIQUE (pincode, carrier_code),
    CONSTRAINT chk_pincode_format CHECK (pincode ~ '^[1-9][0-9]{5}$'),
    CONSTRAINT chk_unserviceable_payment CHECK (
        serviceable = TRUE
        OR (cod_available = FALSE AND prepaid_available = FALSE)
    )
);

CREATE INDEX IF NOT EXISTS idx_pincode_serviceability_pincode
    ON pincode_serviceability(pincode);

ALTER TABLE pincode_serviceability
    ALTER COLUMN cod_available SET DEFAULT FALSE,
    ALTER COLUMN prepaid_available SET DEFAULT FALSE,
    ALTER COLUMN source SET DEFAULT 'DEMO_SEED',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_pincode_format'
          AND conrelid = 'pincode_serviceability'::regclass
    ) THEN
        ALTER TABLE pincode_serviceability
            ADD CONSTRAINT chk_pincode_format
            CHECK (pincode ~ '^[1-9][0-9]{5}$');
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_unserviceable_payment'
          AND conrelid = 'pincode_serviceability'::regclass
    ) THEN
        ALTER TABLE pincode_serviceability
            ADD CONSTRAINT chk_unserviceable_payment
            CHECK (
                serviceable = TRUE
                OR (cod_available = FALSE AND prepaid_available = FALSE)
            );
    END IF;
END
$$;

INSERT INTO pincode_serviceability
    (pincode, carrier_code, serviceable, cod_available, prepaid_available, source,
     created_at, updated_at)
VALUES
    ('411001', 'DEMO_COURIER', TRUE, TRUE, TRUE, 'DEMO_SEED',
     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('400001', 'DEMO_COURIER', TRUE, FALSE, TRUE, 'DEMO_SEED',
     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('560001', 'DEMO_COURIER', FALSE, FALSE, FALSE, 'DEMO_SEED',
     CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON CONFLICT (pincode, carrier_code) DO NOTHING;

COMMIT;
