-- Flyway Migration V7: Last working day. Leavers are deactivated, never deleted, to keep payroll history.

ALTER TABLE employees ADD COLUMN left_date DATE NULL;
