// Who may open each page. Mirrors the roles the API accepts for the page's data; SUPER_ADMIN may open all.
export const PAGE_ROLES = {
  '/employees': ['HR_MANAGER', 'PAYROLL_OFFICER', 'ACCOUNTANT', 'DEPARTMENT_MANAGER'],
  '/payroll': ['HR_MANAGER', 'PAYROLL_OFFICER', 'ACCOUNTANT'],
  '/attendance-leaves': ['HR_MANAGER', 'PAYROLL_OFFICER', 'DEPARTMENT_MANAGER'],
  '/loans': ['HR_MANAGER', 'ACCOUNTANT'],
  '/statutory-rules': ['HR_MANAGER', 'PAYROLL_OFFICER', 'ACCOUNTANT'],
  '/reports': ['HR_MANAGER', 'PAYROLL_OFFICER', 'ACCOUNTANT'],
  '/audit-logs': ['HR_MANAGER', 'ACCOUNTANT'],
};
