-- =====================================================================
-- SalesPro CRM - create the application's MySQL account
--
-- Run this once per machine, as root, before starting the backend.
--
--   cmd.exe / bash:
--     mysql -u root -p < scripts/create-app-user.sql
--
--   PowerShell has no "<" input redirection, so pipe it instead:
--     Get-Content scripts/create-app-user.sql -Raw | mysql -u root -p
--
--   Or just open it in MySQL Workbench and run it.
--
-- Replace CHANGE_ME below with the password you will also put in the
-- MYSQL_PASSWORD environment variable. This file is committed, so do not
-- save a real password in it.
--
-- The script is purely additive. It creates one account and grants it
-- rights on one schema. It contains no CREATE TABLE, ALTER TABLE, DROP,
-- DELETE, UPDATE or TRUNCATE against salespro_crm, so running it cannot
-- change any table or any row.
--
-- Safe to run more than once.
-- =====================================================================

-- Restricted to localhost, so the account is not reachable over the
-- network. IF NOT EXISTS makes a re-run harmless and leaves an existing
-- password untouched.
CREATE USER IF NOT EXISTS 'Pavithra16'@'localhost'
    IDENTIFIED BY 'CHANGE_ME';

-- Confined to the salespro_crm schema. The account gets nothing on any
-- other database and no server-wide privilege.
--
--   SELECT/INSERT/UPDATE/DELETE  the CRUD the REST API performs
--   CREATE/ALTER/INDEX/REFERENCES what Flyway needs for a future
--                                 additive migration (V5 and later)
--
-- Deliberately NOT granted:
--   DROP          blocks DROP TABLE, TRUNCATE TABLE (which needs DROP)
--                 and RENAME TABLE
--   CREATE USER   cannot touch any account
--   GRANT OPTION  cannot escalate its own privileges
--   SUPER, PROCESS, FILE, RELOAD and every other administrative
--                 privilege: these are global-only and cannot be granted
--                 by a statement scoped to one schema
GRANT SELECT, INSERT, UPDATE, DELETE,
      CREATE, ALTER, INDEX, REFERENCES
    ON salespro_crm.*
    TO 'Pavithra16'@'localhost';

-- CREATE USER and GRANT apply immediately; FLUSH PRIVILEGES is only
-- required after editing the mysql.* tables directly.

SHOW GRANTS FOR 'Pavithra16'@'localhost';
