-- Deterministic seed dataset for rowguard-jpa HR demo (MySQL 8.x / MariaDB 11.x).
-- Produces the same 18 default bad rows across 6 column checks as PostgreSQL seed.sql.

CREATE TABLE IF NOT EXISTS departments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(32),
    name VARCHAR(120)
);

CREATE TABLE IF NOT EXISTS employees (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(255),
    email VARCHAR(255),
    status VARCHAR(20),
    grade INT,
    bio TEXT,
    notes TEXT,
    hire_date DATE,
    department_id BIGINT,
    CONSTRAINT fk_emp_dept FOREIGN KEY (department_id) REFERENCES departments(id)
);

CREATE TABLE IF NOT EXISTS leave_requests (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    employee_id BIGINT,
    type SMALLINT,
    days INT,
    approved TINYINT(1),
    reason TEXT,
    CONSTRAINT fk_lr_emp FOREIGN KEY (employee_id) REFERENCES employees(id)
);

INSERT INTO departments (id, code, name) VALUES
    (1, 'ENG', 'Engineering'),
    (2, 'OPS', 'Operations'),
    (3, 'FIN', 'Finance'),
    (4, 'HR', 'Human Resources'),
    (5, 'MKT', 'Marketing');

-- 60 employees using a recursive CTE sequence:
--   RG001 (employees.status): 3 'ON_SABBATICAL' (ids 10, 20, 30) + 1 'active' (id 40) = 4
--   RG003 (employees.grade):  2 NULL (ids 15, 35) = 2
--   RG005 (employees.bio):    2 > 200 chars (ids 25, 45) = 2
--   notes > 255 chars:        1 x 300 chars (id 50) -> NOT flagged by default; 1 extra with --assume-default-length
INSERT INTO employees (id, full_name, email, status, grade, bio, notes, hire_date, department_id)
WITH RECURSIVE seq(g) AS (
    SELECT 1
    UNION ALL
    SELECT g + 1 FROM seq WHERE g < 60
)
SELECT
    g,
    CONCAT('Employee ', g),
    CONCAT('employee', g, '@example.com'),
    CASE
        WHEN g IN (10, 20, 30) THEN 'ON_SABBATICAL'
        WHEN g = 40 THEN 'active'
        WHEN MOD(g, 7) = 0 THEN 'ON_LEAVE'
        WHEN MOD(g, 11) = 0 THEN 'TERMINATED'
        ELSE 'ACTIVE'
    END,
    CASE
        WHEN g IN (15, 35) THEN NULL
        ELSE MOD(g - 1, 6) + 1
    END,
    CASE
        WHEN g = 25 THEN REPEAT('Senior platform engineer focused on reliability. ', 5)
        WHEN g = 45 THEN REPEAT('Distributed systems architect handling legacy migrations. ', 4)
        ELSE CONCAT('Member of the HR demo team #', g)
    END,
    CASE
        WHEN g = 50 THEN REPEAT('N', 300)
        ELSE CONCAT('Standard onboarding notes for employee ', g)
    END,
    DATE_ADD('2020-01-01', INTERVAL (g * 15) DAY),
    MOD(g - 1, 5) + 1
FROM seq;

-- 40 leave requests:
--   RG002 (leave_requests.type):     2 with 7 (ids 5, 12) + 1 with -1 (id 19) = 3
--   RG003 (leave_requests.approved): 4 NULL (ids 8, 16, 24, 32) = 4
--   RG004 (leave_requests.reason):   3 NULL (ids 11, 22, 33) = 3
INSERT INTO leave_requests (id, employee_id, type, days, approved, reason)
WITH RECURSIVE seq(g) AS (
    SELECT 1
    UNION ALL
    SELECT g + 1 FROM seq WHERE g < 40
)
SELECT
    g,
    MOD(g - 1, 60) + 1,
    CASE
        WHEN g IN (5, 12) THEN 7
        WHEN g = 19 THEN -1
        ELSE MOD(g, 3)
    END,
    MOD(g - 1, 10) + 1,
    CASE
        WHEN g IN (8, 16, 24, 32) THEN NULL
        ELSE MOD(g, 2) = 0
    END,
    CASE
        WHEN g IN (11, 22, 33) THEN NULL
        ELSE CONCAT('Scheduled leave request #', g)
    END
FROM seq;

CREATE USER IF NOT EXISTS 'rowguard_ro'@'%' IDENTIFIED BY 'rowguard_ro';
GRANT SELECT ON rowguard_demo.* TO 'rowguard_ro'@'%';
FLUSH PRIVILEGES;
