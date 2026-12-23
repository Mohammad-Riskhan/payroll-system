-- Flyway Migration V8: Loan recovery follows locked payroll runs

ALTER TABLE payroll_run_lines ADD COLUMN shortfall NUMERIC(12,2) NOT NULL DEFAULT 0.00;

-- An installment only counts as deducted once its payroll is locked
UPDATE loan_installments li JOIN payroll_periods p ON p.period_code = li.pay_period
SET li.status = 'PENDING'
WHERE li.status = 'DEDUCTED' AND p.status <> 'LOCKED';

UPDATE loans l
SET l.remaining_installments = GREATEST(0, l.total_installments -
    (SELECT COUNT(*) FROM loan_installments li WHERE li.loan_id = l.id AND li.status = 'DEDUCTED'))
WHERE l.status = 'ACTIVE';
