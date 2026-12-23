import React from 'react';
import { Printer } from 'lucide-react';
import { formatLKR } from '../utils/formatLKR';
import { useCompany } from '../utils/useCompany';

export const PayslipSheet = ({ payslip, onClose }) => {
  const company = useCompany();

  return (
    <div>
      {/* Printable Payslip Sheet */}
      <div className="payslip-sheet" style={{
        background: '#0f172a',
        border: '1px solid var(--border-color)',
        borderRadius: '12px',
        padding: '1.75rem',
      }}>
        {/* Header */}
        <div style={{ display: 'flex', justifyContent: 'space-between', borderBottom: '2px solid rgba(255,255,255,0.1)', paddingBottom: '1rem', marginBottom: '1.25rem' }}>
          <div>
            <h3 style={{ fontSize: '1.25rem', fontWeight: 800, color: '#fff' }}>{company.name}</h3>
            <p style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>EPF Reg No: {company.epfRegistrationNo} • Company Reg: {company.registrationNo}</p>
          </div>
          <div style={{ textAlign: 'right' }}>
            <div className="badge badge-emerald">CONFIDENTIAL PAYSLIP</div>
            <div className="mono font-semibold" style={{ fontSize: '1.1rem', marginTop: '0.4rem' }}>{payslip.payPeriod}</div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>Issued: {payslip.issuedDate}</div>
          </div>
        </div>

        {/* Employee Meta Grid */}
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(2, 1fr)', gap: '0.85rem', background: 'rgba(255,255,255,0.02)', padding: '1rem', borderRadius: '8px', marginBottom: '1.25rem' }}>
          <div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>EMPLOYEE NAME & NUMBER</div>
            <div style={{ fontWeight: 600, color: '#fff' }}>{payslip.employeeName} ({payslip.empNo})</div>
          </div>
          <div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>NIC / TAX IDENTIFIER</div>
            <div className="mono" style={{ fontWeight: 600, color: '#fff' }}>{payslip.nic}</div>
          </div>
          <div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>DEPARTMENT & DESIGNATION</div>
            <div style={{ color: '#fff' }}>{payslip.department} — {payslip.designation}</div>
          </div>
          <div>
            <div style={{ fontSize: '0.75rem', color: 'var(--text-dim)' }}>BANK REMITTANCE ACCOUNT</div>
            <div className="mono" style={{ color: '#fff' }}>{payslip.accountNo ? `${payslip.bankName} • ${payslip.accountNo}` : 'Not recorded'}</div>
          </div>
        </div>

        {/* Dual Column: Earnings vs Deductions */}
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '1.25rem', marginBottom: '1.25rem' }}>
          {/* Earnings Column */}
          <div style={{ background: 'rgba(16, 185, 129, 0.04)', border: '1px solid rgba(16, 185, 129, 0.2)', borderRadius: '8px', padding: '1rem' }}>
            <div style={{ fontWeight: 700, fontSize: '0.85rem', color: '#34d399', textTransform: 'uppercase', marginBottom: '0.75rem', borderBottom: '1px solid rgba(16, 185, 129, 0.2)', paddingBottom: '0.35rem' }}>
              Earnings & Allowances
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
              {payslip.earnings?.map((item, idx) => (
                <div key={idx} style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.85rem' }}>
                  <span style={{ color: 'var(--text-muted)' }}>{item.componentName}</span>
                  <span className="mono font-semibold">{formatLKR(item.amount)}</span>
                </div>
              ))}
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '1rem', paddingTop: '0.5rem', borderTop: '1px solid rgba(16, 185, 129, 0.2)', fontWeight: 700 }}>
              <span>Total Gross</span>
              <span className="mono" style={{ color: '#34d399' }}>{formatLKR(payslip.grossEarnings)}</span>
            </div>
          </div>

          {/* Deductions Column */}
          <div style={{ background: 'rgba(239, 68, 68, 0.04)', border: '1px solid rgba(239, 68, 68, 0.2)', borderRadius: '8px', padding: '1rem' }}>
            <div style={{ fontWeight: 700, fontSize: '0.85rem', color: '#f87171', textTransform: 'uppercase', marginBottom: '0.75rem', borderBottom: '1px solid rgba(239, 68, 68, 0.2)', paddingBottom: '0.35rem' }}>
              Deductions & Statutory
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: '0.5rem' }}>
              {payslip.deductions?.map((item, idx) => (
                <div key={idx} style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.85rem' }}>
                  <span style={{ color: 'var(--text-muted)' }}>{item.componentName}</span>
                  <span className="mono font-semibold" style={{ color: '#f87171' }}>{formatLKR(item.amount)}</span>
                </div>
              ))}
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '1rem', paddingTop: '0.5rem', borderTop: '1px solid rgba(239, 68, 68, 0.2)', fontWeight: 700 }}>
              <span>Total Deductions</span>
              <span className="mono" style={{ color: '#f87171' }}>{formatLKR(payslip.totalDeductions)}</span>
            </div>
          </div>
        </div>

        {/* Net Payout Banner */}
        <div style={{
          background: 'linear-gradient(135deg, rgba(16, 185, 129, 0.15) 0%, rgba(99, 102, 241, 0.15) 100%)',
          border: '1px solid rgba(16, 185, 129, 0.3)',
          borderRadius: '8px',
          padding: '1rem 1.25rem',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          marginBottom: '1rem',
        }}>
          <div>
            <div style={{ fontSize: '0.8rem', color: 'var(--text-dim)', textTransform: 'uppercase', letterSpacing: '0.05em' }}>NET REMITTANCE AMOUNT</div>
            <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)' }}>Direct Credit to Bank Account</div>
          </div>
          <div className="mono" style={{ fontSize: '1.6rem', fontWeight: 800, color: '#34d399' }}>
            {formatLKR(payslip.netPay)}
          </div>
        </div>

        {/* Employer Statutory Contributions Footer (Non-deductible from employee) */}
        <div style={{ background: 'rgba(255,255,255,0.02)', padding: '0.85rem', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
          <div style={{ fontSize: '0.75rem', fontWeight: 600, color: 'var(--text-dim)', textTransform: 'uppercase', marginBottom: '0.4rem' }}>
            Employer Statutory Contributions (Not Deducted From Pay)
          </div>
          <div style={{ display: 'flex', gap: '2rem', fontSize: '0.825rem' }}>
            <div>
              <span style={{ color: 'var(--text-muted)' }}>EPF Employer (12%): </span>
              <strong className="mono" style={{ color: '#818cf8' }}>{formatLKR(payslip.employerEpf)}</strong>
            </div>
            <div>
              <span style={{ color: 'var(--text-muted)' }}>ETF Employer (3%): </span>
              <strong className="mono" style={{ color: '#34d399' }}>{formatLKR(payslip.employerEtf)}</strong>
            </div>
          </div>
        </div>
      </div>

      <div className="modal-footer no-print" style={{ margin: '1.25rem -1.5rem -1.5rem', padding: '1rem 1.5rem' }}>
        <button onClick={() => window.print()} className="btn btn-primary">
          <Printer size={16} />
          <span>Print Official Payslip</span>
        </button>
        <button onClick={onClose} className="btn btn-secondary">
          Close
        </button>
      </div>
    </div>
  );
};
