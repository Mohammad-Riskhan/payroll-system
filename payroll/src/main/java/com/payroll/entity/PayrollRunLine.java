package com.payroll.entity;

import com.payroll.common.AuditableEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.envers.Audited;
import org.hibernate.envers.RelationTargetAuditMode;

import java.math.BigDecimal;

@Entity
@Table(name = "payroll_run_lines")
@Audited
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PayrollRunLine extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payroll_run_id", nullable = false)
    private PayrollRun payrollRun;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "emp_id", nullable = false)
    @Audited(targetAuditMode = RelationTargetAuditMode.NOT_AUDITED)
    private Employee employee;

    @Column(name = "gross_earnings", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossEarnings;

    @Column(name = "employee_epf", nullable = false, precision = 12, scale = 2)
    private BigDecimal employeeEpf;

    @Column(name = "apit_tax", nullable = false, precision = 12, scale = 2)
    private BigDecimal apitTax;

    @Column(name = "net_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal netPay;

    /** Deductions that exceeded the earnings and could not be taken; net pay is zero when set. */
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal shortfall = BigDecimal.ZERO;

    // Details as they were for this payroll; later employee changes must not alter them

    @Column(name = "basic_salary", precision = 12, scale = 2)
    private BigDecimal basicSalary;

    private String department;

    private String designation;

    @Column(name = "bank_name", length = 100)
    private String bankName;

    @Column(name = "bank_branch", length = 100)
    private String bankBranch;

    @Column(name = "bank_account_no", length = 50)
    private String bankAccountNo;

    @Column(name = "epf_liable_earnings", precision = 12, scale = 2)
    private BigDecimal epfLiableEarnings;

    @Column(name = "employer_epf", precision = 12, scale = 2)
    private BigDecimal employerEpf;

    @Column(name = "employer_etf", precision = 12, scale = 2)
    private BigDecimal employerEtf;

    @Column(name = "other_deductions", precision = 12, scale = 2)
    private BigDecimal otherDeductions;
}
