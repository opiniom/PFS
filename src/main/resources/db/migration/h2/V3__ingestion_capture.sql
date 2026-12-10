ALTER TABLE ledger_entries ADD COLUMN captured_at TIMESTAMP(6);
ALTER TABLE ledger_entries ADD COLUMN time_basis VARCHAR(24);
ALTER TABLE ledger_entries ADD COLUMN capture_group VARCHAR(64);
ALTER TABLE ledger_entries ADD COLUMN duplicate_suspected BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE ledger_entries ADD COLUMN duplicate_of_id BIGINT;
CREATE INDEX idx_ledger_capture ON ledger_entries(owner_id, capture_group, captured_at);
