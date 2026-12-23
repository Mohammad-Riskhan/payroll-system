const ALL_ACCOUNTS = [
  { label: 'Super Admin', username: 'admin', role: 'SUPER_ADMIN', desc: 'Full Engine, System & Auditing Control' },
  { label: 'HR Manager', username: 'hrmanager', role: 'HR_MANAGER', desc: 'Employees, Allowances & Leave Approvals' },
  { label: 'Payroll Officer', username: 'payrollofficer', role: 'PAYROLL_OFFICER', desc: 'Calculation Engine & C-Form Generation' },
  { label: 'Accountant', username: 'accountant', role: 'ACCOUNTANT', desc: 'Bank Transfer Batches & Financial Audits' },
  { label: 'Dept Manager', username: 'deptmanager', role: 'DEPARTMENT_MANAGER', desc: 'Attendance & Department Approvals' },
  { label: 'Employee', username: 'employee', role: 'EMPLOYEE', desc: 'Self-Service Payslips & Leave Requests' },
];

// The development server offers every seeded login. The public site offers only the employee, who sees
// nothing but their own records, and only while VITE_DEMO_PASSWORD is set in .env.production.
export const DEMO_PASSWORD = import.meta.env.DEV ? 'Admin@123' : import.meta.env.VITE_DEMO_PASSWORD || '';

export const DEMO_ACCOUNTS = import.meta.env.DEV
  ? ALL_ACCOUNTS
  : ALL_ACCOUNTS.filter((account) => DEMO_PASSWORD && account.role === 'EMPLOYEE');
