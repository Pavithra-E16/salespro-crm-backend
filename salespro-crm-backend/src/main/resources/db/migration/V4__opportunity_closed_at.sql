-- =====================================================================
-- SalesPro CRM - V4 (PostgreSQL)
--
-- The dashboard reports "monthly sales performance", which means
-- grouping WON deals by the month they actually closed. None of the
-- existing dates fit: expected_close_date is a forecast, created_at is
-- when the deal opened, and updated_at moves on any edit.
--
-- closed_at is stamped when a deal moves to WON or LOST and cleared if
-- it is reopened, mirroring activities.completed_at.
-- =====================================================================

ALTER TABLE opportunities
    ADD COLUMN closed_at timestamp(6);

-- Group-by and range-scan support for the monthly performance query.
CREATE INDEX idx_opportunities_closed_at    ON opportunities (closed_at);
CREATE INDEX idx_opportunities_stage_closed ON opportunities (stage, closed_at);

-- Backfill deals closed before this column existed; updated_at is the
-- best estimate available.
UPDATE opportunities
   SET closed_at = updated_at
 WHERE stage IN ('WON', 'LOST')
   AND closed_at IS NULL;
