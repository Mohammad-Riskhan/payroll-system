import { useState, useEffect } from 'react';
import { reportApi } from '../api/reportApi';
import { attendanceApi } from '../api/attendanceApi';
import { leaveApi } from '../api/leaveApi';
import { loanApi } from '../api/loanApi';
import { useAuth } from '../context/AuthContext';
import { Modal } from '../components/Modal';
import { PayslipSheet } from '../components/PayslipSheet';
import { formatLKR } from '../utils/formatLKR';
import { currentPeriod, payPeriods } from '../utils/periods';
import {
  FileText,
  CalendarCheck2,
  Calendar,
  Coins,
  CheckCircle2,
  AlertCircle
} from 'lucide-react';

const TABS = [
  { id: 'payslips', label: 'My Payslips', icon: FileText },
  { id: 'attendance', label: 'My Attendance', icon: CalendarCheck2 },
  { id: 'leave', label: 'My Leave', icon: Calendar },
  { id: 'loans', label: 'My Loans', icon: Coins },
];

const STATUS_BADGES = { APPROVED: 'badge-emerald', REJECTED: 'badge-rose', PENDING: 'badge-amber' };

const today = () => new Date().toLocaleDateString('en-CA');

const EmptyRow = ({ colSpan, children }) => (
  <tr>
    <td colSpan={colSpan} style={{ textAlign: 'center', padding: '2.5rem', color: 'var(--text-muted)' }}>{children}</td>
  </tr>
);

// Self-service page: everything here belongs to the signed-in employee
export const MyPortalView = () => {
  const { user } = useAuth();
  const empId = user?.employeeId;

  const [activeTab, setActiveTab] = useState('payslips');
  const [payslips, setPayslips] = useState([]);
  const [balances, setBalances] = useState([]);
  const [requests, setRequests] = useState([]);
  const [loans, setLoans] = useState([]);
  const [period, setPeriod] = useState(currentPeriod());
  const [attendance, setAttendance] = useState(null);
  const [overtime, setOvertime] = useState(null);
  const [selectedPayslip, setSelectedPayslip] = useState(null);
  const [leaveForm, setLeaveForm] = useState({ leaveTypeId: '', startDate: today(), endDate: today() });
  const [refresh, setRefresh] = useState(0);
  const [feedback, setFeedback] = useState(null);

  useEffect(() => {
    if (!empId) return;
    Promise.all([
      reportApi.getIssuedPayslips(empId),
      leaveApi.getBalances(empId, new Date().getFullYear()),
      leaveApi.getEmployeeRequests(empId),
      loanApi.getEmployeeLoans(empId),
    ])
      .then(([payslipRes, balanceRes, requestRes, loanRes]) => {
        setPayslips(payslipRes.data || []);
        setBalances(balanceRes.data || []);
        setRequests(requestRes.data || []);
        setLoans(loanRes.data || []);
      })
      .catch(() => setFeedback({ type: 'error', text: 'Your records could not be loaded. Please try again.' }));
  }, [empId, refresh]);

  useEffect(() => {
    if (!empId) return;
    Promise.all([
      attendanceApi.getEmployeeAttendance(empId, period),
      attendanceApi.getEmployeeOvertime(empId, period),
    ])
      .then(([attendanceRes, overtimeRes]) => {
        setAttendance(attendanceRes.data || null);
        setOvertime(overtimeRes.data || null);
      })
      .catch(() => setFeedback({ type: 'error', text: 'Your attendance could not be loaded. Please try again.' }));
  }, [empId, period]);

  const handleApplyLeave = async (e) => {
    e.preventDefault();
    try {
      await leaveApi.apply({
        empId,
        leaveTypeId: Number(leaveForm.leaveTypeId || balances[0]?.leaveTypeId),
        startDate: leaveForm.startDate,
        endDate: leaveForm.endDate,
      });
      setFeedback({ type: 'success', text: 'Leave request sent for approval.' });
      setRefresh((n) => n + 1);
    } catch (err) {
      setFeedback({ type: 'error', text: err.response?.data?.message || 'Failed to apply for leave.' });
    }
  };

  if (!empId) {
    return (
      <div className="page-body">
        <div className="glass-card" style={{ textAlign: 'center', padding: '3rem', color: 'var(--text-muted)' }}>
          This account is not linked to an employee record. Please contact HR.
        </div>
      </div>
    );
  }

  return (
    <div className="page-body">
      <div style={{ marginBottom: '1.75rem' }}>
        <h1 style={{ fontSize: '1.75rem', margin: 0, fontWeight: 700 }}>My Self-Service</h1>
        <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', marginTop: '0.25rem' }}>
          Your payslips, attendance, leave and loans
        </p>
      </div>

      {feedback && (
        <div style={{
          padding: '0.85rem 1.25rem',
          borderRadius: 'var(--radius-md)',
          marginBottom: '1.5rem',
          display: 'flex',
          alignItems: 'center',
          gap: '0.75rem',
          background: feedback.type === 'success' ? 'rgba(16, 185, 129, 0.15)' : 'rgba(239, 68, 68, 0.15)',
          border: `1px solid ${feedback.type === 'success' ? 'rgba(16, 185, 129, 0.3)' : 'rgba(239, 68, 68, 0.3)'}`,
          color: feedback.type === 'success' ? '#34d399' : '#f87171',
        }}>
          {feedback.type === 'success' ? <CheckCircle2 size={18} /> : <AlertCircle size={18} />}
          <span>{feedback.text}</span>
        </div>
      )}

      <div className="tabs-nav">
        {TABS.map(({ id, label, icon: Icon }) => (
          <button key={id} onClick={() => setActiveTab(id)} className={`tab-btn ${activeTab === id ? 'active' : ''}`}>
            <Icon size={16} />
            <span>{label}</span>
          </button>
        ))}
      </div>

      {activeTab === 'payslips' && (
        <div className="glass-card" style={{ padding: 0 }}>
          <div className="table-container" style={{ border: 'none' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Pay Period</th>
                  <th className="text-right">Gross (LKR)</th>
                  <th className="text-right">Deductions (LKR)</th>
                  <th className="text-right">Net Pay (LKR)</th>
                  <th style={{ textAlign: 'center' }}>Payslip</th>
                </tr>
              </thead>
              <tbody>
                {payslips.length === 0 ? (
                  <EmptyRow colSpan={5}>No payslips yet. They appear here once payroll is finalized.</EmptyRow>
                ) : payslips.map((ps) => (
                  <tr key={ps.id}>
                    <td className="mono font-semibold">{ps.payPeriod}</td>
                    <td className="mono text-right">{formatLKR(ps.grossEarnings)}</td>
                    <td className="mono text-right" style={{ color: '#f87171' }}>{formatLKR(ps.totalDeductions)}</td>
                    <td className="mono text-right font-semibold" style={{ color: '#34d399' }}>{formatLKR(ps.netPay)}</td>
                    <td style={{ textAlign: 'center' }}>
                      <button onClick={() => setSelectedPayslip(ps)} className="btn btn-secondary btn-sm">
                        <FileText size={14} />
                        <span>View / Print</span>
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {activeTab === 'attendance' && (
        <div className="glass-card">
          <div className="form-group" style={{ maxWidth: '200px' }}>
            <label className="form-label">Pay Period</label>
            <select className="form-control mono" value={period} onChange={(e) => setPeriod(e.target.value)}>
              {payPeriods().map((p) => <option key={p} value={p}>{p}</option>)}
            </select>
          </div>
          {attendance || overtime ? (
            <div style={{ display: 'flex', gap: '2.5rem', flexWrap: 'wrap' }}>
              {[
                ['Worked Days', attendance?.workedDays ?? '—'],
                ['No-Pay Days', attendance?.noPayDays ?? '—'],
                ['Overtime Hours', overtime?.otHours ?? 0],
                ['Overtime Pay', formatLKR(overtime?.otAmount)],
              ].map(([label, value]) => (
                <div key={label}>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)', textTransform: 'uppercase' }}>{label}</div>
                  <div className="mono font-semibold" style={{ fontSize: '1.15rem', color: '#fff' }}>{value}</div>
                </div>
              ))}
            </div>
          ) : (
            <p style={{ color: 'var(--text-muted)' }}>No attendance recorded for {period}.</p>
          )}
        </div>
      )}

      {activeTab === 'leave' && (
        <>
          <div className="stats-grid">
            {balances.map((b) => (
              <div key={b.leaveTypeId} className="glass-card">
                <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>{b.leaveTypeName} {b.year}</div>
                <div className="mono font-semibold" style={{ fontSize: '1.4rem', color: '#34d399' }}>{b.remainingDays} days left</div>
                <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>{b.usedDays} of {b.allocatedDays} used</div>
              </div>
            ))}
          </div>

          <form onSubmit={handleApplyLeave} className="glass-card" style={{ marginBottom: '1.5rem' }}>
            <div className="card-title" style={{ marginBottom: '1rem' }}>Apply for Leave</div>
            <div className="form-row">
              <div className="form-group">
                <label className="form-label">Leave Type</label>
                <select
                  className="form-control"
                  value={leaveForm.leaveTypeId || balances[0]?.leaveTypeId || ''}
                  onChange={(e) => setLeaveForm({ ...leaveForm, leaveTypeId: e.target.value })}
                  required
                >
                  {balances.map((b) => <option key={b.leaveTypeId} value={b.leaveTypeId}>{b.leaveTypeName}</option>)}
                </select>
              </div>
              <div className="form-group">
                <label className="form-label">Start Date</label>
                <input
                  type="date"
                  className="form-control"
                  value={leaveForm.startDate}
                  onChange={(e) => setLeaveForm({ ...leaveForm, startDate: e.target.value })}
                  required
                />
              </div>
              <div className="form-group">
                <label className="form-label">End Date</label>
                <input
                  type="date"
                  className="form-control"
                  min={leaveForm.startDate}
                  value={leaveForm.endDate}
                  onChange={(e) => setLeaveForm({ ...leaveForm, endDate: e.target.value })}
                  required
                />
              </div>
            </div>
            <button type="submit" className="btn btn-primary">Send Request</button>
          </form>

          <div className="glass-card" style={{ padding: 0 }}>
            <div className="table-container" style={{ border: 'none' }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Leave Type</th>
                    <th>Start Date</th>
                    <th>End Date</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {requests.length === 0 ? (
                    <EmptyRow colSpan={4}>No leave requests yet.</EmptyRow>
                  ) : requests.map((r) => (
                    <tr key={r.id}>
                      <td>{r.leaveTypeName}</td>
                      <td className="mono">{r.startDate}</td>
                      <td className="mono">{r.endDate}</td>
                      <td><span className={`badge ${STATUS_BADGES[r.status]}`}>{r.status}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}

      {activeTab === 'loans' && (
        <div className="glass-card" style={{ padding: 0 }}>
          <div className="table-container" style={{ border: 'none' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Loan #</th>
                  <th className="text-right">Amount (LKR)</th>
                  <th className="text-right">Installment (LKR)</th>
                  <th className="text-right">Installments Left</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {loans.length === 0 ? (
                  <EmptyRow colSpan={5}>You have no loans.</EmptyRow>
                ) : loans.map((loan) => (
                  <tr key={loan.id}>
                    <td className="mono">#{loan.id}</td>
                    <td className="mono text-right">{formatLKR(loan.loanAmount)}</td>
                    <td className="mono text-right">{formatLKR(loan.installmentAmount)}</td>
                    <td className="mono text-right">{loan.remainingInstallments} of {loan.totalInstallments}</td>
                    <td><span className={`badge ${loan.status === 'ACTIVE' ? 'badge-amber' : 'badge-emerald'}`}>{loan.status}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <Modal
        isOpen={!!selectedPayslip}
        onClose={() => setSelectedPayslip(null)}
        title="Official Sri Lankan Employee Payslip"
        subtitle={`Period: ${selectedPayslip?.payPeriod}`}
        maxWidth="750px"
      >
        {selectedPayslip && <PayslipSheet payslip={selectedPayslip} onClose={() => setSelectedPayslip(null)} />}
      </Modal>
    </div>
  );
};
