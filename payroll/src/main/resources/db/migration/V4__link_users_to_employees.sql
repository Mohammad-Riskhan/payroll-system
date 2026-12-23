-- Flyway Migration V4: Link login accounts to employee records for self-service

ALTER TABLE users ADD COLUMN employee_id BIGINT NULL;
ALTER TABLE users ADD CONSTRAINT uk_users_employee UNIQUE (employee_id);
ALTER TABLE users ADD CONSTRAINT fk_users_employee FOREIGN KEY (employee_id) REFERENCES employees(id);

-- The seeded demo login 'employee' belongs to the demo employee EMP004
UPDATE users SET employee_id = (SELECT id FROM employees WHERE emp_no = 'EMP004')
WHERE username = 'employee' AND email = 'employee@lankaprecision.lk';
