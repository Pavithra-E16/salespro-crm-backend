-- =====================================================================
-- Demo data for local development: one SALES user plus 5 leads,
-- 5 customers, 5 opportunities and 5 activities. The businesses are
-- schools, hospitals, travel agencies and hotels that want websites
-- or web applications built.
--
-- Run against the LOCAL database only (never production):
--   psql -h localhost -U postgres -d salespro_crm -f scripts/seed-demo-data.sql
--
-- Safe to re-run: rows are matched by email / title and skipped if present.
-- Sales user login: sales@salespro.com / Sales@123
-- =====================================================================

BEGIN;

-- ---------------------------------------------------------------- user
INSERT INTO users (full_name, email, password, role, active)
VALUES ('Ravi Kumar', 'sales@salespro.com',
        '$2a$10$9qD/8S0RTFzlF8PvoxYElOiUH3WgaFerDlESgCHxLIGjYlalaYlJW',
        'SALES', true)
ON CONFLICT (email) DO NOTHING;

-- --------------------------------------------------------------- leads
INSERT INTO leads (first_name, last_name, email, phone, company, source, status, assigned_to, notes)
SELECT v.first_name, v.last_name, v.email, v.phone, v.company, v.source, v.status,
       (SELECT id FROM users WHERE email = 'sales@salespro.com'), v.notes
FROM (VALUES
  ('Lakshmi', 'Narayanan', 'principal@greenvalleyschool.in', '+91 98450 11223',
   'Green Valley International School', 'Website', 'NEW',
   'Wants a school website with admissions enquiry form, events gallery and notice board.'),
  ('Dr. Suresh', 'Reddy', 'admin@sunrisehospitals.in', '+91 99000 44556',
   'Sunrise Multispeciality Hospital', 'Referral', 'CONTACTED',
   'Needs an online appointment booking web app with doctor schedules and SMS reminders.'),
  ('Meera', 'Iyer', 'meera@wanderlusttravels.in', '+91 97311 77889',
   'Wanderlust Tours & Travels', 'Social Media', 'QUALIFIED',
   'Looking for a tour package booking website with payment gateway and enquiry CRM.'),
  ('Arjun', 'Malhotra', 'gm@royalpalmhotel.in', '+91 98860 22334',
   'Royal Palm Hotel & Resorts', 'Cold Call', 'CONTACTED',
   'Wants a hotel website with room booking engine and integration with OTA channels.'),
  ('Kavya', 'Shetty', 'kavya@brightminds.edu.in', '+91 96320 55667',
   'Bright Minds Coaching Centre', 'Google Ads', 'LOST',
   'Asked for a student portal with online tests; chose a cheaper off-the-shelf LMS.')
) AS v(first_name, last_name, email, phone, company, source, status, notes)
WHERE NOT EXISTS (SELECT 1 FROM leads l WHERE l.email = v.email);

-- ----------------------------------------------------------- customers
INSERT INTO customers (first_name, last_name, email, phone, company, address, city, state, country)
SELECT v.*
FROM (VALUES
  ('Ramesh', 'Gupta', 'it@stjosephsschool.in', '+91 80 2345 6789',
   'St. Joseph''s Public School', '12 Residency Road', 'Bengaluru', 'Karnataka', 'India'),
  ('Dr. Anitha', 'Rao', 'director@carewellhospital.in', '+91 40 2789 1122',
   'CareWell Hospital', '45 Banjara Hills Road No. 3', 'Hyderabad', 'Telangana', 'India'),
  ('Vivek', 'Sharma', 'ops@skyhightravels.in', '+91 11 4567 8899',
   'SkyHigh Travels Pvt Ltd', '88 Connaught Place', 'New Delhi', 'Delhi', 'India'),
  ('Priya', 'Menon', 'sales@seasidegrandhotel.in', '+91 484 236 5577',
   'Seaside Grand Hotel', '7 Marine Drive', 'Kochi', 'Kerala', 'India'),
  ('Sanjay', 'Patel', 'sanjay@cityschoolgroup.in', '+91 79 2656 3344',
   'City Group of Schools', '21 CG Road, Navrangpura', 'Ahmedabad', 'Gujarat', 'India')
) AS v(first_name, last_name, email, phone, company, address, city, state, country)
WHERE NOT EXISTS (SELECT 1 FROM customers c WHERE c.email = v.email);

-- ------------------------------------------------------- opportunities
INSERT INTO opportunities (customer_id, title, amount, expected_close_date, stage, assigned_to, description, closed_at)
SELECT c.id, v.title, v.amount, v.close_date::date, v.stage,
       (SELECT id FROM users WHERE email = 'sales@salespro.com'), v.description, v.closed_at::timestamp
FROM (VALUES
  ('it@stjosephsschool.in', 'School ERP & Parent Portal Web App', 450000.00, '2027-01-15', 'PROPOSAL',
   'Fees, attendance, report cards and a parent login portal.', NULL),
  ('director@carewellhospital.in', 'Hospital Website Redesign + Appointment Booking', 320000.00, '2026-12-20', 'NEGOTIATION',
   'Responsive website, doctor directory and online OPD booking.', NULL),
  ('ops@skyhightravels.in', 'Travel Booking Portal', 600000.00, '2026-11-25', 'WON',
   'Flight + hotel package booking with Razorpay payments.', '2026-11-25 16:30:00'),
  ('sales@seasidegrandhotel.in', 'Hotel Website with Booking Engine', 250000.00, '2027-02-10', 'PROSPECTING',
   'New brand website, room booking engine and Google Hotel Ads setup.', NULL),
  ('sanjay@cityschoolgroup.in', 'Multi-campus School Websites', 180000.00, '2026-11-10', 'LOST',
   'Five campus websites on one CMS; lost on price.', '2026-11-12 11:00:00')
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
  ('Intro call with Green Valley School', 'Understand admission season timelines and website pages needed.',
   'CALL', '2026-12-03 11:00:00', 'PENDING', 'principal@greenvalleyschool.in', NULL, NULL),
  ('Demo appointment booking app to Sunrise Hospital', 'Show doctor schedule and SMS reminder flow.',
   'MEETING', '2026-12-05 15:00:00', 'PENDING', 'admin@sunrisehospitals.in', NULL, NULL),
  ('Send travel portal proposal to Wanderlust', 'Proposal with package booking scope and pricing.',
   'EMAIL', '2026-11-28 10:00:00', 'COMPLETED', 'meera@wanderlusttravels.in', NULL, '2026-11-28 10:20:00'),
  ('Negotiation meeting with CareWell Hospital', 'Discuss AMC and hosting costs.',
   'MEETING', '2026-12-08 12:00:00', 'PENDING', NULL, 'director@carewellhospital.in', NULL),
  ('Prepare booking engine scope for Seaside Grand', 'List room types, rate plans and OTA integrations.',
   'TASK', '2026-12-10 18:00:00', 'PENDING', NULL, 'sales@seasidegrandhotel.in', NULL)
) AS v(title, description, type, due_date, status, lead_email, cust_email, completed_at)
WHERE NOT EXISTS (SELECT 1 FROM activities a WHERE a.title = v.title);

COMMIT;
