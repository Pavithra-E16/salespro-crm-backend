-- =====================================================================
-- SalesPro CRM - V3 (PostgreSQL)
--
-- On MySQL this widened second-precision timestamp columns to
-- microseconds so a LocalDateTime written by Hibernate came back
-- unchanged on re-read.
--
-- PostgreSQL's timestamp already stores microseconds, so the columns are
-- correct as created. They are stated explicitly as timestamp(6) here to
-- keep the version history aligned with the MySQL one and to document
-- the precision the application relies on.
-- =====================================================================

ALTER TABLE users
    ALTER COLUMN created_at TYPE timestamp(6),
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN updated_at TYPE timestamp(6),
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP(6);

ALTER TABLE leads
    ALTER COLUMN created_at TYPE timestamp(6),
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN updated_at TYPE timestamp(6),
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP(6);

ALTER TABLE customers
    ALTER COLUMN created_at TYPE timestamp(6),
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN updated_at TYPE timestamp(6),
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP(6);

ALTER TABLE opportunities
    ALTER COLUMN created_at TYPE timestamp(6),
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN updated_at TYPE timestamp(6),
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP(6);

ALTER TABLE activities
    ALTER COLUMN created_at   TYPE timestamp(6),
    ALTER COLUMN created_at   SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN updated_at   TYPE timestamp(6),
    ALTER COLUMN updated_at   SET DEFAULT CURRENT_TIMESTAMP(6),
    ALTER COLUMN due_date     TYPE timestamp(6),
    ALTER COLUMN completed_at TYPE timestamp(6);
