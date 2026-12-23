import { useState, useEffect } from 'react';
import { reportApi } from '../api/reportApi';
import { payrollApi } from '../api/payrollApi';
import { downloadBankCsv } from '../utils/downloadBankCsv';
import { useAuth } from '../context/AuthContext';
import { Modal } from '../components/Modal';
import { errorMessage, nullIfNotFound } from '../utils/apiError';
import { currentPeriod, payPeriods } from '../utils/periods';
import { PayslipSheet } from '../components/PayslipSheet';
import {
  FileSpreadsheet,
  Printer,
  Download,
  FileText,
  RefreshCw
} from 'lucide-react';

export const ReportsPayslipsView = () => {
  const { hasRole } = useAuth();
  const canSeeCForm = hasRole('PAYROLL_OFFICER') || hasRole('ACCOUNTANT');
  const [periodCode, setPeriodCode] = useState(currentPeriod());
  const [activeTab, setActiveTab] = useState(canSeeCForm ? 'epf-cform' : 'payslips');
  const [epfReport, setEpfReport] = useState(null);
  const [payslips, setPayslips] = useState([]);
  const [payrollRun, setPayrollRun] = useState(null);
  const [loading, setLoading] = useState(false);
  const [downloadingCsv, setDownloadingCsv] = useState(false);
  const [error, setError] = useState('');

  // Payslip detail modal
  const [selectedPayslip, setSelectedPayslip] = useState(null);
  const [isPayslipOpen, setIsPayslipOpen] = useState(false);

  const loadReports = async (period) => {
    setLoading(true);
    setError('');
    try {
      const [epfRes, slipsRes, runRes] = await Promise.all([
        canSeeCForm ? nullIfNotFound(reportApi.getEPFCForm(period)) : { data: null },
        reportApi.getAllPayslips(period),
        nullIfNotFound(payrollApi.getRunByPeriod(period)),
      ]);

      setEpfReport(epfRes.data);
      setPayslips(slipsRes.data || []);
      setPayrollRun(runRes.data);
    } catch (err) {
      setError(errorMessage(err, 'Failed to load reports.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- shows the loading state while fetching
    loadReports(periodCode);
    // eslint-disable-next-line react-hooks/exhaustive-deps -- the loader is new on every render; only the period matters
  }, [periodCode]);

  const formatLKR = (amount) => {
    if (amount === undefined || amount === null) return 'LKR 0.00';
    return `LKR ${Number(amount).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
  };

  const handleDownloadCsv = async () => {
    if (!payrollRun?.id) return;
    setDownloadingCsv(true);
    setError('');
    try {
      await downloadBankCsv(payrollRun.id);
    } catch (err) {
      setError(err.message);
    } finally {
      setDownloadingCsv(false);
    }
  };

  return (
    <div className="page-body">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.75rem', flexWrap: 'wrap', gap: '1rem' }} className="no-print">
        <div>
          <h1 style={{ fontSize: '1.75rem', margin: 0, fontWeight: 700 }}>Statutory Reporting & Payslips</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '0.875rem', marginTop: '0.25rem' }}>
            Official EPF 'C' Form returns, staff payslips, and corporate bank transfer remittances
          </p>
        </div>

        <div style={{ display: 'flex', gap: '0.75rem', alignItems: 'center' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', background: 'rgba(15,23,42,0.6)', padding: '0.35rem 0.75rem', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-color)' }}>
            <span style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Period:</span>
            <select
              value={periodCode}
              onChange={(e) => setPeriodCode(e.target.value)}
              disabled={loading}
              className="mono font-semibold"
              style={{ background: 'transparent', border: 'none', color: '#fff', fontSize: '0.9rem', outline: 'none', cursor: 'pointer' }}
            >
              {payPeriods(periodCode).map((p) => (
                <option key={p} value={p} style={{ background: '#1e293b' }}>{p}</option>
              ))}
            </select>
          </div>

          <button onClick={() => window.print()} className="btn btn-primary">
            <Printer size={16} />
            <span>Print Current Report</span>
          </button>

          {payrollRun?.status === 'LOCKED' && canSeeCForm && (
            <button
              onClick={handleDownloadCsv}
              className="btn btn-secondary"
              disabled={downloadingCsv}
            >
              <Download size={16} />
              <span>{downloadingCsv ? 'Downloading...' : 'Download Bank CSV'}</span>
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="no-print" style={{ padding: '0.85rem 1.25rem', borderRadius: 'var(--radius-md)', marginBottom: '1.5rem', background: 'rgba(239, 68, 68, 0.15)', border: '1px solid rgba(239, 68, 68, 0.3)', color: '#f87171' }}>
          {error}
        </div>
      )}

      {/* Tabs */}
      <div className="tabs-nav no-print">
        {canSeeCForm && (
          <button
            onClick={() => setActiveTab('epf-cform')}
            className={`tab-btn ${activeTab === 'epf-cform' ? 'active' : ''}`}
          >
            <FileSpreadsheet size={16} />
            <span>Statutory EPF Form 'C' Return</span>
          </button>
        )}
        <button
          onClick={() => setActiveTab('payslips')}
          className={`tab-btn ${activeTab === 'payslips' ? 'active' : ''}`}
        >
          <FileText size={16} />
          <span>Monthly Payslip Register ({payslips.length})</span>
        </button>
      </div>

      {/* Tab 1: EPF Form C */}
      {activeTab === 'epf-cform' && (
        <div>
          {loading ? (
            <div style={{ textAlign: 'center', padding: '3rem', color: 'var(--text-muted)' }}>
              <RefreshCw size={24} className="animate-spin" style={{ margin: '0 auto 0.5rem' }} />
              <p>Generating EPF Form C Report...</p>
            </div>
          ) : epfReport ? (
            <div className="glass-card" style={{ padding: '2rem' }}>
              {/* Official C-Form Sri Lankan Header */}
              <div style={{ textAlign: 'center', borderBottom: '2px solid rgba(255,255,255,0.15)', paddingBottom: '1.5rem', marginBottom: '1.5rem' }}>
                <div style={{ fontSize: '0.8rem', fontWeight: 700, color: '#34d399', letterSpacing: '0.08em', textTransform: 'uppercase', marginBottom: '0.25rem' }}>
                  Central Bank of Sri Lanka • Employees' Provident Fund Department
                </div>
                <h2 style={{ fontSize: '1.5rem', fontWeight: 800, color: '#fff' }}>
                  FORM "C" (MONTHLY CONTRIBUTION RETURN)
                </h2>
                <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', marginTop: '0.35rem' }}>
                  Under Section 10 of the Employees' Provident Fund Act No. 15 of 1958
                </div>
              </div>

              {/* Employer Particulars */}
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '1rem', background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', marginBottom: '1.5rem' }}>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>EMPLOYER NAME</div>
                  <div style={{ fontWeight: 600, color: '#fff' }}>{epfReport.companyName}</div>
                </div>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>EPF REGISTRATION NO.</div>
                  <div className="mono font-semibold" style={{ color: '#818cf8' }}>{epfReport.epfRegistrationNo}</div>
                </div>
                <div>
                  <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>CONTRIBUTION MONTH / YEAR</div>
                  <div className="mono font-semibold" style={{ color: '#34d399' }}>{epfReport.periodCode}</div>
                </div>
              </div>

              {/* Member Schedule Table */}
              <div className="table-container" style={{ marginBottom: '1.5rem' }}>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Line</th>
                      <th>Member #</th>
                      <th>Member Full Name</th>
                      <th>NIC No.</th>
                      <th className="text-right">Total Earnings (LKR)</th>
                      <th className="text-right">Member 8% (LKR)</th>
                      <th className="text-right">Employer 12% (LKR)</th>
                      <th className="text-right">Total 20% (LKR)</th>
                    </tr>
                  </thead>
                  <tbody>
                    {epfReport.records?.map((rec, idx) => (
                      <tr key={idx}>
                        <td className="mono text-dim">{idx + 1}</td>
                        <td className="mono font-semibold" style={{ color: '#818cf8' }}>{rec.empNo}</td>
                        <td className="font-semibold text-main">{rec.employeeName}</td>
                        <td className="mono text-dim">{rec.nic}</td>
                        <td className="mono text-right">{formatLKR(rec.epfLiableEarnings)}</td>
                        <td className="mono text-right font-semibold" style={{ color: '#fbbf24' }}>{formatLKR(rec.employeeEpf8)}</td>
                        <td className="mono text-right font-semibold" style={{ color: '#818cf8' }}>{formatLKR(rec.employerEpf12)}</td>
                        <td className="mono text-right font-semibold" style={{ color: '#34d399' }}>{formatLKR(rec.totalEpf20)}</td>
                      </tr>
                    ))}
                  </tbody>
                  <tfoot>
                    <tr style={{ background: 'rgba(30, 41, 59, 0.9)', fontWeight: 700 }}>
                      <td colSpan="4" style={{ textTransform: 'uppercase', letterSpacing: '0.04em' }}>
                        Grand Totals ({epfReport.records?.length || 0} Members)
                      </td>
                      <td className="mono text-right font-semibold">{formatLKR(epfReport.totalGrossForEpf)}</td>
                      <td className="mono text-right font-semibold" style={{ color: '#fbbf24' }}>{formatLKR(epfReport.totalEmployeeContribution)}</td>
                      <td className="mono text-right font-semibold" style={{ color: '#818cf8' }}>{formatLKR(epfReport.totalEmployerContribution)}</td>
                      <td className="mono text-right font-semibold" style={{ color: '#34d399', fontSize: '1rem' }}>
                        {formatLKR(epfReport.grandTotalContribution)}
                      </td>
                    </tr>
                  </tfoot>
                </table>
              </div>

              {/* Statutory Certification Block */}
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: '2rem', marginTop: '2rem', paddingTop: '1.5rem', borderTop: '1px solid var(--border-color)' }}>
                <div>
                  <p style={{ fontSize: '0.8rem', color: 'var(--text-muted)', lineHeight: 1.5 }}>
                    I certify that the particulars furnished above are correct and that the total remittance of <strong>{formatLKR(epfReport.grandTotalContribution)}</strong> covers the correct statutory contributions for the period.
                  </p>
                  <div style={{ marginTop: '2.5rem', borderTop: '1px dashed var(--border-color)', paddingTop: '0.5rem', fontSize: '0.75rem', color: 'var(--text-dim)' }}>
                    Signature of Employer / Authorized Officer & Official Stamp
                  </div>
                </div>
                <div style={{ textAlign: 'right' }}>
                  <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)' }}>Date: {new Date().toLocaleDateString()}</div>
                  <div style={{ marginTop: '2.5rem', borderTop: '1px dashed var(--border-color)', paddingTop: '0.5rem', fontSize: '0.75rem', color: 'var(--text-dim)' }}>
                    Central Bank / Labour Department Acknowledgement
                  </div>
                </div>
              </div>
            </div>
          ) : (
            <div className="glass-card" style={{ textAlign: 'center', padding: '3rem', color: 'var(--text-muted)' }}>
              No calculated payroll run found for period {periodCode}. Please compute payroll in the Payroll Execution Hub first.
            </div>
          )}
        </div>
      )}

      {/* Tab 2: Payslip Directory */}
      {activeTab === 'payslips' && (
        <div className="glass-card" style={{ padding: 0 }}>
          <div className="table-container" style={{ border: 'none' }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Emp #</th>
                  <th>Employee Name</th>
                  <th>Department</th>
                  <th>Designation</th>
                  <th>Pay Period</th>
                  <th className="text-right">Gross (LKR)</th>
                  <th className="text-right">Deductions (LKR)</th>
                  <th className="text-right">Net Pay (LKR)</th>
                  <th style={{ textAlign: 'center' }}>Action</th>
                </tr>
              </thead>
              <tbody>
                {payslips.length === 0 ? (
                  <tr>
                    <td colSpan="9" style={{ textAlign: 'center', padding: '3rem', color: 'var(--text-muted)' }}>
                      No payslips found for period {periodCode}.
                    </td>
                  </tr>
                ) : (
                  payslips.map((ps) => (
                    <tr key={ps.id}>
                      <td className="mono font-semibold" style={{ color: '#818cf8' }}>{ps.empNo}</td>
                      <td className="font-semibold text-main">{ps.employeeName}</td>
                      <td><span className="badge badge-indigo">{ps.department}</span></td>
                      <td>{ps.designation}</td>
                      <td className="mono">{ps.payPeriod}</td>
                      <td className="mono text-right">{formatLKR(ps.grossEarnings)}</td>
                      <td className="mono text-right" style={{ color: '#f87171' }}>{formatLKR(ps.totalDeductions)}</td>
                      <td className="mono text-right font-semibold" style={{ color: '#34d399' }}>{formatLKR(ps.netPay)}</td>
                      <td style={{ textAlign: 'center' }}>
                        <button
                          onClick={() => {
                            setSelectedPayslip(ps);
                            setIsPayslipOpen(true);
                          }}
                          className="btn btn-secondary btn-sm"
                        >
                          <FileText size={14} />
                          <span>View / Print</span>
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Payslip Modal */}
      <Modal
        isOpen={isPayslipOpen}
        onClose={() => setIsPayslipOpen(false)}
        title="Official Sri Lankan Employee Payslip"
        subtitle={`Period: ${periodCode}`}
        maxWidth="750px"
      >
        {selectedPayslip && (
          <PayslipSheet payslip={selectedPayslip} onClose={() => setIsPayslipOpen(false)} />
        )}
      </Modal>
    </div>
  );
};
