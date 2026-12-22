-- Deterministic seed dataset for rowguard-jpa HR demo (PostgreSQL 16).
-- Tables intentionally omit NOT NULL constraints and use TEXT for bio/notes to simulate drifted legacy schemas.

CREATE TABLE IF NOT EXISTS departments (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(32),
    name VARCHAR(120)
);

CREATE TABLE IF NOT EXISTS employees (
    id BIGSERIAL PRIMARY KEY,
    full_name VARCHAR(255),
    email VARCHAR(255),
    status VARCHAR(20),
    grade INTEGER,
    bio TEXT,
    notes TEXT,
    hire_date DATE,
    department_id BIGINT REFERENCES departments(id)
);

CREATE TABLE IF NOT EXISTS leave_requests (
    id BIGSERIAL PRIMARY KEY,
    employee_id BIGINT REFERENCES employees(id),
    type SMALLINT,
    days INTEGER,
    approved BOOLEAN,
    reason TEXT
);

-- 5 departments
INSERT INTO departments (id, code, name) VALUES
    (1, 'ENG', 'Engineering'),
    (2, 'OPS', 'Operations'),
    (3, 'FIN', 'Finance'),
    (4, 'HR', 'Human Resources'),
    (5, 'MKT', 'Marketing');

SELECT setval('departments_id_seq', 5, true);

-- 60 employees:
--   RG001 (employees.status): 3 'ON_SABBATICAL' (ids 10, 20, 30) + 1 'active' (id 40) = 4
--   RG003 (employees.grade):  2 NULL (ids 15, 35) = 2
--   RG005 (employees.bio):    2 > 200 chars (ids 25, 45) = 2
--   notes > 255 chars:        1 x 300 chars (id 50) -> NOT flagged by default; 1 extra with --assume-default-length
INSERT INTO employees (id, full_name, email, status, grade, bio, notes, hire_date, department_id)
SELECT
    g AS id,
    'Employee ' || g AS full_name,
    'employee' || g || '@example.com' AS email,
    CASE
        WHEN g IN (10, 20, 30) THEN 'ON_SABBATICAL'
        WHEN g = 40 THEN 'active'
        WHEN g % 7 = 0 THEN 'ON_LEAVE'
        WHEN g % 11 = 0 THEN 'TERMINATED'
        ELSE 'ACTIVE'
    END AS status,
    CASE
        WHEN g IN (15, 35) THEN NULL
        ELSE ((g - 1) % 6) + 1
    END AS grade,
    CASE
        WHEN g = 25 THEN repeat('Senior platform engineer focused on reliability. ', 5) -- 245 chars (> 200)
        WHEN g = 45 THEN repeat('Distributed systems architect handling legacy migrations. ', 4) -- 224 chars (> 200)
        ELSE 'Member of the HR demo team #' || g
    END AS bio,
    CASE
        WHEN g = 50 THEN repeat('N', 300) -- 300 chars (> 255); must NOT fail default scan
        ELSE 'Standard onboarding notes for employee ' || g
    END AS notes,
    DATE '2020-01-01' + (g * 15) AS hire_date,
    ((g - 1) % 5) + 1 AS department_id
FROM generate_series(1, 60) AS g;

SELECT setval('employees_id_seq', 60, true);

-- 40 leave requests:
--   RG002 (leave_requests.type):     2 with 7 (ids 5, 12) + 1 with -1 (id 19) = 3
--   RG003 (leave_requests.approved): 4 NULL (ids 8, 16, 24, 32) = 4
--   RG004 (leave_requests.reason):   3 NULL (ids 11, 22, 33) = 3
INSERT INTO leave_requests (id, employee_id, type, days, approved, reason)
SELECT
    g AS id,
    ((g - 1) % 60) + 1 AS employee_id,
    CASE
        WHEN g IN (5, 12) THEN 7
        WHEN g = 19 THEN -1
        ELSE (g % 3)
    END AS type,
    ((g - 1) % 10) + 1 AS days,
    CASE
        WHEN g IN (8, 16, 24, 32) THEN NULL
        ELSE (g % 2 = 0)
    END AS approved,
    CASE
        WHEN g IN (11, 22, 33) THEN NULL
        ELSE 'Scheduled leave request #' || g
    END AS reason
FROM generate_series(1, 40) AS g;

SELECT setval('leave_requests_id_seq', 40, true);

-- Read-only role used by rowguard scans
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rowguard_ro') THEN
        CREATE ROLE rowguard_ro LOGIN PASSWORD 'rowguard_ro';
    END IF;
END
$$;

REVOKE ALL ON SCHEMA public FROM rowguard_ro;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM rowguard_ro;
GRANT USAGE ON SCHEMA public TO rowguard_ro;
GRANT SELECT ON departments, employees, leave_requests TO rowguard_ro;
