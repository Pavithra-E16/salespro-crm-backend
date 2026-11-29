-- =====================================================================
-- SalesPro CRM - V3
--
-- Problem this fixes:
-- Java LocalDateTime carries microseconds, but a plain MySQL `timestamp`
-- column stores whole seconds. Immediately after a POST the API returned
--   "createdAt": "2026-11-27T15:34:18.735618"
-- while re-reading the same row returned
--   "createdAt": "2026-11-27T15:34:19"
-- (rounded up, so even the second differed). That inconsistency would
-- break date equality checks and sorting in the React frontend.
--
-- Widening the columns to (6) makes MySQL store exactly what Hibernate
-- writes, so a value never changes after a round trip.
-- =====================================================================

ALTER TABLE `users`
    MODIFY COLUMN `created_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `updated_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6);

ALTER TABLE `leads`
    MODIFY COLUMN `created_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `updated_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6);

ALTER TABLE `customers`
    MODIFY COLUMN `created_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `updated_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6);

ALTER TABLE `opportunities`
    MODIFY COLUMN `created_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `updated_at` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6);

ALTER TABLE `activities`
    MODIFY COLUMN `created_at`   timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `updated_at`   timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),
    MODIFY COLUMN `due_date`     datetime(6) NOT NULL,
    MODIFY COLUMN `completed_at` datetime(6) NULL;
