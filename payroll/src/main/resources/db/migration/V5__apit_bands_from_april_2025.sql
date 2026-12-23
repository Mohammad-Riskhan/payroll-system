-- Flyway Migration V5: APIT bands in force from 1 April 2025
--
-- Monthly relief stays at 150,000. Yearly bands above it: first 1,000,000 at 6%, then three bands
-- of 500,000 at 18%, 24% and 30%, and the balance at 36%. V2 seeded the older bands (6/12/18/24/30/36,
-- 500,000 each). Those are closed, not deleted, so earlier periods keep their own rules.

UPDATE statutory_rules SET effective_to = '2025-03-31'
WHERE effective_to IS NULL AND effective_from < '2025-04-01'
  AND rule_type IN ('APIT_SLAB_SIZE', 'APIT_RATE_SLAB_2', 'APIT_RATE_SLAB_3', 'APIT_RATE_SLAB_4', 'APIT_RATE_SLAB_5');

INSERT INTO statutory_rules (rule_type, rate_or_slab_value, effective_from, created_by) VALUES
('APIT_SLAB_SIZE_1', 83333.33, '2025-04-01', 'SYSTEM'),
('APIT_SLAB_SIZE_2', 41666.67, '2025-04-01', 'SYSTEM'),
('APIT_SLAB_SIZE_3', 41666.67, '2025-04-01', 'SYSTEM'),
('APIT_SLAB_SIZE_4', 41666.67, '2025-04-01', 'SYSTEM'),
('APIT_SLAB_SIZE_5', 0.00, '2025-04-01', 'SYSTEM'), -- band not in use
('APIT_RATE_SLAB_2', 18.00, '2025-04-01', 'SYSTEM'),
('APIT_RATE_SLAB_3', 24.00, '2025-04-01', 'SYSTEM'),
('APIT_RATE_SLAB_4', 30.00, '2025-04-01', 'SYSTEM'),
('APIT_RATE_SLAB_5', 36.00, '2025-04-01', 'SYSTEM');
