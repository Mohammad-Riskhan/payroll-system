import React from 'react';
import { NavLink } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { PAGE_ROLES } from '../config/pageRoles';
import {
  LayoutDashboard,
  Users,
  Calculator,
  CalendarCheck2,
  Coins,
  Scale,
  FileSpreadsheet,
  ShieldCheck,
  LogOut,
  UserCircle,
  Building2
} from 'lucide-react';

export const Sidebar = () => {
  const { user, logout, hasRole, isStaff } = useAuth();

  const navItems = [
    {
      to: '/',
      label: isStaff ? 'Executive Dashboard' : 'My Self-Service',
      icon: isStaff ? LayoutDashboard : UserCircle,
    },
    {
      to: '/employees',
      label: 'Employee Directory',
      icon: Users,
    },
    {
      to: '/payroll',
      label: 'Payroll Execution Hub',
      icon: Calculator,
    },
    {
      to: '/attendance-leaves',
      label: 'Attendance & Leaves',
      icon: CalendarCheck2,
    },
    {
      to: '/loans',
      label: 'Staff Loans',
      icon: Coins,
    },
    {
      to: '/statutory-rules',
      label: 'Statutory Rules Strategy',
      icon: Scale,
    },
    {
      to: '/reports',
      label: 'Payslips & Statutory C-Form',
      icon: FileSpreadsheet,
    },
    {
      to: '/audit-logs',
      label: 'Audit Trail & Compliance',
      icon: ShieldCheck,
    },
  ];

  const primaryRole = user?.roles?.[0]?.replace('ROLE_', '') || 'USER';

  return (
    <aside className="sidebar no-print">
      <div className="sidebar-header">
        <div className="logo-badge">
          <Building2 size={24} />
        </div>
        <div className="brand-info">
          <h2>LankaPay</h2>
          <p>Precision Payroll LK</p>
        </div>
      </div>

      <nav className="sidebar-nav">
        <div className="nav-category">Core Operations</div>
        {navItems.filter(item => !PAGE_ROLES[item.to] || PAGE_ROLES[item.to].some(hasRole)).map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/'}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Icon size={18} />
              <span>{item.label}</span>
            </NavLink>
          );
        })}
      </nav>

      <div className="sidebar-footer">
        <div className="user-card">
          <div className="user-avatar">
            {user?.username?.substring(0, 2).toUpperCase() || 'LK'}
          </div>
          <div className="user-info">
            <div className="user-name">{user?.username}</div>
            <div className="user-role">{primaryRole}</div>
          </div>
          <button
            onClick={logout}
            className="btn-icon"
            title="Log Out"
          >
            <LogOut size={16} />
          </button>
        </div>
      </div>
    </aside>
  );
};
