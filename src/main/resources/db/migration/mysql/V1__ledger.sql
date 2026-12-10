CREATE TABLE accounts (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE, password_hash VARCHAR(100) NOT NULL, display_name VARCHAR(60) NOT NULL, created_at TIMESTAMP(6) NOT NULL);
CREATE TABLE devices (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, name VARCHAR(60) NOT NULL, token_hash VARCHAR(64) NOT NULL UNIQUE, revoked BOOLEAN NOT NULL, created_at TIMESTAMP(6) NOT NULL);
CREATE TABLE ledger_entries (id BIGINT AUTO_INCREMENT PRIMARY KEY, version BIGINT NOT NULL DEFAULT 0, owner_id BIGINT NOT NULL, amount NUMERIC(12,0) NOT NULL CHECK(amount > 0), merchant VARCHAR(200) NOT NULL, kind VARCHAR(20) NOT NULL, category VARCHAR(30) NOT NULL, source VARCHAR(32) NOT NULL, occurred_at TIMESTAMP(6) NOT NULL, received_at TIMESTAMP(6) NOT NULL, note VARCHAR(500), settled BOOLEAN NOT NULL DEFAULT FALSE, deleted BOOLEAN NOT NULL DEFAULT FALSE, dedup_key VARCHAR(64) UNIQUE, payload_hash VARCHAR(64));
CREATE INDEX idx_ledger_owner_date ON ledger_entries(owner_id, occurred_at, id);
CREATE TABLE monthly_budgets (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, month_key VARCHAR(7) NOT NULL, amount NUMERIC(12,0) NOT NULL CHECK(amount >= 0), CONSTRAINT uk_budget_owner_month UNIQUE(owner_id,month_key));
CREATE TABLE saving_goals (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, title VARCHAR(100) NOT NULL, target_amount NUMERIC(12,0) NOT NULL, saved_amount NUMERIC(12,0) NOT NULL, target_date DATE NOT NULL);
CREATE TABLE recurring_rules (id BIGINT AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, merchant VARCHAR(200) NOT NULL, amount NUMERIC(12,0) NOT NULL, kind VARCHAR(20) NOT NULL, category VARCHAR(30) NOT NULL, day_of_month INT NOT NULL CHECK(day_of_month BETWEEN 1 AND 31), starts_on DATE NOT NULL, active BOOLEAN NOT NULL);


ALTER TABLE devices ADD CONSTRAINT fk_devices_owner FOREIGN KEY (owner_id) REFERENCES accounts(id);
ALTER TABLE ledger_entries ADD CONSTRAINT fk_ledger_entries_owner FOREIGN KEY (owner_id) REFERENCES accounts(id);
ALTER TABLE monthly_budgets ADD CONSTRAINT fk_monthly_budgets_owner FOREIGN KEY (owner_id) REFERENCES accounts(id);
ALTER TABLE saving_goals ADD CONSTRAINT fk_saving_goals_owner FOREIGN KEY (owner_id) REFERENCES accounts(id);
ALTER TABLE recurring_rules ADD CONSTRAINT fk_recurring_rules_owner FOREIGN KEY (owner_id) REFERENCES accounts(id);
