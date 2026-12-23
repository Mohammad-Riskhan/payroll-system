-- Flyway Migration V6: Component for correcting tax over-deducted in a locked period

INSERT INTO pay_components (code, name, type, is_taxable, is_epf_liable, created_by) VALUES
('TAX_ADJUSTMENT', 'Prior Period Tax Adjustment', 'EARNING', FALSE, FALSE, 'SYSTEM');
