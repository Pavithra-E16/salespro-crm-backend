-- =====================================================================
-- SalesPro CRM - V4
--
-- Why this column is needed:
-- The dashboard has to report "monthly sales performance", which means
-- grouping WON deals by the month they actually closed. The schema had
-- no such date. The alternatives were all wrong:
--   * expected_close_date is a forecast, is nullable, and is not when
--     the deal really closed;
--   * created_at is when the deal was opened, not won;
--   * updated_at changes on any edit, so a typo fix would silently move
--     revenue into a different month.
--
-- closed_at is stamped when a deal moves to WON or LOST and cleared if
-- it is reopened, mirroring activities.completed_at which already works
-- this way.
-- =====================================================================

ALTER TABLE `opportunities`
    ADD COLUMN `closed_at` datetime(6) NULL AFTER `stage`;

-- Group-by and range-scan support for the monthly performance query.
CREATE INDEX `idx_opportunities_closed_at` ON `opportunities` (`closed_at`);
CREATE INDEX `idx_opportunities_stage_closed` ON `opportunities` (`stage`, `closed_at`);

-- Backfill existing closed deals. updated_at is the best estimate
-- available for deals that were closed before this column existed;
-- without it they would be invisible to every monthly report.
UPDATE `opportunities`
   SET `closed_at` = `updated_at`
 WHERE `stage` IN ('WON', 'LOST')
   AND `closed_at` IS NULL;
