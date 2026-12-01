-- =====================================================================
-- SalesPro CRM - V2 (PostgreSQL)
-- Adds the columns, indexes and constraints the CRM specification needs
-- but the original schema was missing. Every statement is additive.
--
-- MySQL's "ON UPDATE CURRENT_TIMESTAMP" has no PostgreSQL equivalent and
-- is not needed: every entity stamps updated_at itself via Hibernate's
-- @UpdateTimestamp.
-- =====================================================================

-- 1. users: created AND updated timestamps on all entities
ALTER TABLE users
    ADD COLUMN updated_at timestamp DEFAULT CURRENT_TIMESTAMP;

-- 2. leads: "Notes" field + indexes for filtering and email search
ALTER TABLE leads
    ADD COLUMN notes text;

CREATE INDEX idx_leads_status     ON leads (status);
CREATE INDEX idx_leads_source     ON leads (source);
CREATE INDEX idx_leads_email      ON leads (email);
CREATE INDEX idx_leads_created_at ON leads (created_at);

-- 3. customers: Address/City/State/Country as separate fields, and a
--    unique email. PostgreSQL, like MySQL, allows many NULLs in a
--    UNIQUE index, so customers converted from a lead with no email
--    still insert fine.
ALTER TABLE customers
    ADD COLUMN city       varchar(100),
    ADD COLUMN state      varchar(100),
    ADD COLUMN country    varchar(100),
    ADD COLUMN updated_at timestamp DEFAULT CURRENT_TIMESTAMP;

CREATE UNIQUE INDEX uq_customers_email ON customers (email);
CREATE INDEX idx_customers_company     ON customers (company);

-- 4. opportunities: description, updated_at, and the business rule
--    "Amount must be greater than zero" (so the old DEFAULT 0.00 goes).
ALTER TABLE opportunities
    ADD COLUMN description text,
    ADD COLUMN updated_at  timestamp DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE opportunities
    ALTER COLUMN amount DROP DEFAULT;

ALTER TABLE opportunities
    ADD CONSTRAINT chk_opportunity_amount_positive CHECK (amount > 0);

CREATE INDEX idx_opportunities_stage      ON opportunities (stage);
CREATE INDEX idx_opportunities_close_date ON opportunities (expected_close_date);

-- 5. activities: completion timestamp, updated_at, and an index for the
--    /upcoming and /overdue endpoints (status + due_date).
ALTER TABLE activities
    ADD COLUMN completed_at timestamp,
    ADD COLUMN updated_at   timestamp DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX idx_activities_status_due ON activities (status, due_date);
