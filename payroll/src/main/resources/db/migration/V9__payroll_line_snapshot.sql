-- Flyway Migration V9: Keep what a payslip was calculated from, so later employee changes do not alter it

ALTER TABLE payroll_run_lines
    ADD COLUMN basic_salary NUMERIC(12,2) NULL,
    ADD COLUMN department VARCHAR(255) NULL,
    ADD COLUMN designation VARCHAR(255) NULL,
    ADD COLUMN bank_name VARCHAR(100) NULL,
    ADD COLUMN bank_branch VARCHAR(100) NULL,
    ADD COLUMN bank_account_no VARCHAR(50) NULL,
    ADD COLUMN epf_liable_earnings NUMERIC(12,2) NULL,
    ADD COLUMN employer_epf NUMERIC(12,2) NULL,
    ADD COLUMN employer_etf NUMERIC(12,2) NULL,
    ADD COLUMN other_deductions NUMERIC(12,2) NULL;

-- Existing lines: contributions come from their own payslips, the rest from the employee as recorded today.
-- No calculated amount is changed.
UPDATE payroll_run_lines l
JOIN employees e ON e.id = l.emp_id
LEFT JOIN departments d ON d.id = e.department_id
LEFT JOIN designations g ON g.id = e.designation_id
LEFT JOIN payslips p ON p.payroll_run_line_id = l.id
SET l.basic_salary = e.basic_salary,
    l.department = d.name,
    l.designation = g.title,
    l.epf_liable_earnings = ROUND(l.employee_epf / 0.08, 2),
    l.employer_epf = COALESCE((SELECT SUM(i.amount) FROM payslip_items i
        WHERE i.payslip_id = p.id AND i.component_name LIKE 'EPF Employer%'), 0),
    l.employer_etf = COALESCE((SELECT SUM(i.amount) FROM payslip_items i
        WHERE i.payslip_id = p.id AND i.component_name LIKE 'ETF Employer%'), 0),
    l.other_deductions = COALESCE((SELECT SUM(i.amount) FROM payslip_items i
        WHERE i.payslip_id = p.id AND i.type = 'DEDUCTION'), 0);

UPDATE payroll_run_lines l
JOIN employee_bank_details b ON b.emp_id = l.emp_id
SET l.bank_name = b.bank_name, l.bank_branch = b.branch_name, l.bank_account_no = b.account_no;
