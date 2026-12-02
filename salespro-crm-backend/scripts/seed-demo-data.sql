-- =====================================================================
-- Demo data for development: one ADMIN user, one SALES user, and
-- 5 leads, 5 customers, 5 opportunities and 5 activities. The businesses
-- are schools, payroll firms, hospitals, travel agencies and hotels that
-- want software (websites, web apps, ERPs) built.
--
-- Run against a DEV database only (never production):
--   Supabase: Dashboard -> SQL Editor -> New query -> paste this file -> Run
--   psql:     psql "<connection string>" -f scripts/seed-demo-data.sql
--
-- Safe to re-run: rows are matched by email / title and skipped if present.
--
-- Logins:
--   Admin: pavithra@salespro.com / Pavithra@123
--   Sales: sales@salespro.com    / sales@123
-- =====================================================================

BEGIN;

-- --------------------------------------------------------------- users
-- Re-running resets these two users' name, password and role.
INSERT INTO users (full_name, email, password, role, active)
VALUES
  ('Pavithra', 'pavithra@salespro.com',
   '$2a$10$md5Nd1dEGr/CQcvIoc5GreL2tcYz785E/G61KofxyUKORGwCpNize',
   'ADMIN', true),
  ('Sales', 'sales@salespro.com',
   '$2a$10$rEoC.2OvmdDCOFPqMvGznufZj2lVbDnRZfcsCreXK3.IiuUiCzYAi',
   'SALES', true)
ON CONFLICT (email) DO UPDATE
   SET full_name = EXCLUDED.full_name,
       password  = EXCLUDED.password,
       role      = EXCLUDED.role,
       active    = true;

-- Remove the admin user from an earlier version of this script, if it
-- exists and nothing is assigned to it.
DELETE FROM users u
 WHERE u.email = 'admin@salespro.com'
   AND NOT EXISTS (SELECT 1 FROM leads         WHERE assigned_to = u.id)
   AND NOT EXISTS (SELECT 1 FROM opportunities WHERE assigned_to = u.id)
   AND NOT EXISTS (SELECT 1 FROM activities    WHERE assigned_to = u.id);

-- --------------------------------------------------------------- leads
INSERT INTO leads (first_name, last_name, email, phone, company, source, status, assigned_to, notes)
SELECT v.first_name, v.last_name, v.email, v.phone, v.company, v.source, v.status,
       (SELECT id FROM users WHERE email = 'sales@salespro.com'), v.notes
FROM (VALUES
  ('Lakshmi', 'Narayanan', 'principal@greenvalleyschool.in', '+91 98450 11223',
   'Green Valley International School', 'Website', 'NEW',
   'Wants a school management system: admissions, fee collection, attendance and a parent app.'),
  ('Rahul', 'Bansal', 'hr@nexgenpayroll.in', '+91 98100 33445',
   'NexGen Payroll Services', 'Referral', 'CONTACTED',
   'Needs a multi-client payroll web app with PF/ESI/TDS calculation and payslip generation.'),
  ('Dr. Suresh', 'Reddy', 'admin@sunrisehospitals.in', '+91 99000 44556',
   'Sunrise Multispeciality Hospital', 'Google Ads', 'QUALIFIED',
   'Looking for a hospital management system: OPD booking, billing, pharmacy and lab reports.'),
  ('Meera', 'Iyer', 'meera@wanderlusttravels.in', '+91 97311 77889',
   'Wanderlust Tours & Travels', 'Social Media', 'CONTACTED',
   'Wants a tour package booking portal with payment gateway and enquiry tracking.'),
  ('Arjun', 'Malhotra', 'gm@royalpalmhotel.in', '+91 98860 22334',
   'Royal Palm Hotel & Resorts', 'Cold Call', 'LOST',
   'Asked for a hotel PMS with booking engine; went with an existing SaaS product.')
) AS v(first_name, last_name, email, phone, company, source, status, notes)
WHERE NOT EXISTS (SELECT 1 FROM leads l WHERE l.email = v.email);

-- ----------------------------------------------------------- customers
INSERT INTO customers (first_name, last_name, email, phone, company, address, city, state, country)
SELECT v.*
FROM (VALUES
  ('Ramesh', 'Gupta', 'it@stjosephsschool.in', '+91 80 2345 6789',
   'St. Joseph''s Public School', '12 Residency Road', 'Bengaluru', 'Karnataka', 'India'),
  ('Neha', 'Kapoor', 'finance@paysmartsolutions.in', '+91 22 4012 7788',
   'PaySmart HR & Payroll Solutions', '301 Andheri Kurla Road', 'Mumbai', 'Maharashtra', 'India'),
  ('Dr. Anitha', 'Rao', 'director@carewellhospital.in', '+91 40 2789 1122',
   'CareWell Hospital', '45 Banjara Hills Road No. 3', 'Hyderabad', 'Telangana', 'India'),
  ('Vivek', 'Sharma', 'ops@skyhightravels.in', '+91 11 4567 8899',
   'SkyHigh Travels Pvt Ltd', '88 Connaught Place', 'New Delhi', 'Delhi', 'India'),
  ('Priya', 'Menon', 'sales@seasidegrandhotel.in', '+91 484 236 5577',
   'Seaside Grand Hotel', '7 Marine Drive', 'Kochi', 'Kerala', 'India')
) AS v(first_name, last_name, email, phone, company, address, city, state, country)
WHERE NOT EXISTS (SELECT 1 FROM customers c WHERE c.email = v.email);

-- ------------------------------------------------------- opportunities
INSERT INTO opportunities (customer_id, title, amount, expected_close_date, stage, assigned_to, description, closed_at)
SELECT c.id, v.title, v.amount, v.close_date::date, v.stage,
       (SELECT id FROM users WHERE email = 'sales@salespro.com'), v.description, v.closed_at::timestamp
FROM (VALUES
  ('it@stjosephsschool.in', 'School ERP & Parent Portal', 450000.00, '2027-01-15', 'PROPOSAL',
   'Fees, attendance, timetable, report cards and a parent login portal.', NULL),
  ('finance@paysmartsolutions.in', 'Cloud Payroll Processing Platform', 750000.00, '2026-12-22', 'NEGOTIATION',
   'Multi-tenant payroll with statutory compliance, bank transfer files and employee self-service.', NULL),
  ('director@carewellhospital.in', 'Hospital Management System (HMS)', 900000.00, '2026-11-25', 'WON',
   'OPD/IPD, billing, pharmacy inventory and lab report modules.', '2026-11-25 16:30:00'),
  ('ops@skyhightravels.in', 'Travel Booking Portal', 600000.00, '2027-02-10', 'PROSPECTING',
   'Flight + hotel package booking with Razorpay payments.', NULL),
  ('sales@seasidegrandhotel.in', 'Hotel Website with Booking Engine', 250000.00, '2026-11-10', 'LOST',
   'Brand website and room booking engine; lost on price.', '2026-11-12 11:00:00')
) AS v(cust_email, title, amount, close_date, stage, description, closed_at)
JOIN customers c ON c.email = v.cust_email
WHERE NOT EXISTS (SELECT 1 FROM opportunities o WHERE o.title = v.title);

-- ---------------------------------------------------------- activities
-- Each activity belongs to exactly one lead OR one customer.
INSERT INTO activities (title, description, type, due_date, status, lead_id, customer_id, assigned_to, completed_at)
SELECT v.title, v.description, v.type, v.due_date::timestamp, v.status,
       (SELECT id FROM leads WHERE email = v.lead_email),
       (SELECT id FROM customers WHERE email = v.cust_email),
       (SELECT id FROM users WHERE email = 'sales@salespro.com'),
       v.completed_at::timestamp
FROM (VALUES
  ('Intro call with Green Valley School', 'Understand admission season timelines and modules needed.',
   'CALL', '2026-12-04 11:00:00', 'PENDING', 'principal@greenvalleyschool.in', NULL, NULL),
  ('Payroll demo for NexGen Payroll', 'Walk through salary structure setup, PF/ESI and payslips.',
   'MEETING', '2026-12-06 15:00:00', 'PENDING', 'hr@nexgenpayroll.in', NULL, NULL),
  ('Send HMS proposal to Sunrise Hospital', 'Proposal with module-wise scope and pricing.',
   'EMAIL', '2026-11-28 10:00:00', 'COMPLETED', 'admin@sunrisehospitals.in', NULL, '2026-11-28 10:20:00'),
  ('Negotiation meeting with PaySmart', 'Discuss per-employee pricing, AMC and hosting.',
   'MEETING', '2026-12-09 12:00:00', 'PENDING', NULL, 'finance@paysmartsolutions.in', NULL),
  ('Prepare SRS for St. Joseph''s School ERP', 'Document fee structure, exam patterns and roles.',
   'TASK', '2026-11-30 18:00:00', 'PENDING', NULL, 'it@stjosephsschool.in', NULL)
) AS v(title, description, type, due_date, status, lead_email, cust_email, completed_at)
WHERE NOT EXISTS (SELECT 1 FROM activities a WHERE a.title = v.title);

COMMIT;
