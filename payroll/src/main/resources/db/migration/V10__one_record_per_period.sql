-- Flyway Migration V10: Two requests at the same moment must not create the same record twice

ALTER TABLE leave_balances ADD CONSTRAINT uk_leave_balance UNIQUE (emp_id, leave_type_id, year);
ALTER TABLE attendance ADD CONSTRAINT uk_attendance_period UNIQUE (emp_id, pay_period);
ALTER TABLE overtime ADD CONSTRAINT uk_overtime_period UNIQUE (emp_id, pay_period);
ALTER TABLE payroll_runs ADD CONSTRAINT uk_payroll_run_period UNIQUE (payroll_period_id);
ALTER TABLE bank_transfer_batches ADD CONSTRAINT uk_bank_batch_run UNIQUE (payroll_run_id);
