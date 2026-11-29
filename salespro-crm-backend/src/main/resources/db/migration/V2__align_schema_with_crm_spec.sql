-- =====================================================================
-- SalesPro CRM - V2
-- Adds the columns, indexes and constraints the CRM specification needs
-- but the original schema was missing. Nothing is dropped or recreated;
-- every statement is additive.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. users: spec requires created AND updated timestamps on all entities
-- ---------------------------------------------------------------------
ALTER TABLE `users`
    ADD COLUMN `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER `created_at`;

-- ---------------------------------------------------------------------
-- 2. leads: "Notes" field + indexes for status/source filtering and
--    email search (GET /api/leads supports filter + search)
-- ---------------------------------------------------------------------
ALTER TABLE `leads`
    ADD COLUMN `notes` text NULL AFTER `source`;

CREATE INDEX `idx_leads_status`     ON `leads` (`status`);
CREATE INDEX `idx_leads_source`     ON `leads` (`source`);
CREATE INDEX `idx_leads_email`      ON `leads` (`email`);
CREATE INDEX `idx_leads_created_at` ON `leads` (`created_at`);

-- ---------------------------------------------------------------------
-- 3. customers: spec lists Address, City, State, Country as separate
--    fields. `address` is kept as the street line.
--    Unique email supports "duplicate email handling"; MySQL permits
--    multiple NULLs in a UNIQUE index, so customers converted from a
--    lead that had no email still insert fine.
-- ---------------------------------------------------------------------
ALTER TABLE `customers`
    ADD COLUMN `city`    varchar(100) NULL AFTER `address`,
    ADD COLUMN `state`   varchar(100) NULL AFTER `city`,
    ADD COLUMN `country` varchar(100) NULL AFTER `state`,
    ADD COLUMN `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER `created_at`;

CREATE UNIQUE INDEX `uq_customers_email` ON `customers` (`email`);
CREATE INDEX `idx_customers_company`     ON `customers` (`company`);

-- ---------------------------------------------------------------------
-- 4. opportunities: "Description" field, updated_at, and enforcement of
--    the business rule "Amount must be greater than zero".
--    The old DEFAULT 0.00 is dropped because it contradicts that rule.
-- ---------------------------------------------------------------------
ALTER TABLE `opportunities`
    ADD COLUMN `description` text NULL AFTER `title`,
    ADD COLUMN `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER `created_at`;

ALTER TABLE `opportunities`
    ALTER COLUMN `amount` DROP DEFAULT;

ALTER TABLE `opportunities`
    ADD CONSTRAINT `chk_opportunity_amount_positive` CHECK (`amount` > 0);

CREATE INDEX `idx_opportunities_stage`       ON `opportunities` (`stage`);
CREATE INDEX `idx_opportunities_close_date`  ON `opportunities` (`expected_close_date`);

-- ---------------------------------------------------------------------
-- 5. activities: completion timestamp required by
--    "Completed activities must have an appropriate completion
--    timestamp", plus updated_at and an index for the
--    /upcoming and /overdue endpoints which filter on status + due_date.
-- ---------------------------------------------------------------------
ALTER TABLE `activities`
    ADD COLUMN `completed_at` datetime NULL AFTER `status`,
    ADD COLUMN `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP
        ON UPDATE CURRENT_TIMESTAMP AFTER `created_at`;

CREATE INDEX `idx_activities_status_due` ON `activities` (`status`, `due_date`);
