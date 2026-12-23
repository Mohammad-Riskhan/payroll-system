package com.payroll.service.impl;

import com.payroll.common.BadRequestException;
import com.payroll.common.ResourceNotFoundException;
import com.payroll.dto.BankTransferBatchResponse;
import com.payroll.dto.PayrollRunLineResponse;
import com.payroll.dto.PayrollRunResponse;
import com.payroll.entity.*;
import com.payroll.repository.*;
import com.payroll.service.AuditLogService;
import com.payroll.service.PayrollEngineService;
import com.payroll.statutory.StatutoryCalculationStrategy;
import com.payroll.statutory.StatutoryStrategyFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PayrollEngineServiceImpl implements PayrollEngineService {

    /** Splitting a loan into equal installments can leave a few cents over. */
    private static final BigDecimal ROUNDING_TOLERANCE = BigDecimal.ONE;

    private final PayrollPeriodRepository periodRepository;
    private final PayrollRunRepository payrollRunRepository;
    private final PayrollRunLineRepository payrollRunLineRepository;
    private final PayslipRepository payslipRepository;
    private final PayslipItemRepository payslipItemRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeBankDetailRepository bankDetailRepository;
    private final EmployeeSalaryComponentRepository salaryComponentRepository;
    private final AttendanceRepository attendanceRepository;
    private final OvertimeRepository overtimeRepository;
    private final LoanRepository loanRepository;
    private final LoanInstallmentRepository loanInstallmentRepository;
    private final BankTransferBatchRepository bankTransferBatchRepository;
    private final StatutoryStrategyFactory statutoryStrategyFactory;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public PayrollRunResponse calculatePayroll(String periodCode) {
        log.info("Initiating payroll calculation for period: {}", periodCode);

        // 1. Resolve or create Payroll Period
        PayrollPeriod period = periodRepository.findWithLockByPeriodCode(periodCode)
                .orElseGet(() -> {
                    YearMonth ym = YearMonth.parse(periodCode, DateTimeFormatter.ofPattern("yyyy-MM"));
                    return periodRepository.save(PayrollPeriod.builder()
                            .periodCode(periodCode)
                            .startDate(ym.atDay(1))
                            .endDate(ym.atEndOfMonth())
                            .status("OPEN")
                            .build());
                });

        // 2. Check immutability constraint: Locked runs must never be recalculated
        Optional<PayrollRun> currentRun = payrollRunRepository.findWithLockByPayrollPeriodId(period.getId());
        currentRun.ifPresent(existingRun -> {
            if ("LOCKED".equalsIgnoreCase(existingRun.getStatus())) {
                throw new BadRequestException("Payroll run for period " + periodCode +
                        " is LOCKED and strictly immutable. It cannot be recalculated or altered.");
            }
        });

        LocalDate effectiveDate = period.getEndDate();
        StatutoryCalculationStrategy strategy = statutoryStrategyFactory.getDefaultStrategy();

        // 3. Create or reuse draft payroll run
        PayrollRun payrollRun = currentRun
                .orElse(PayrollRun.builder()
                        .payrollPeriod(period)
                        .status("DRAFT")
                        .totalGross(BigDecimal.ZERO)
                        .totalNet(BigDecimal.ZERO)
                        .build());

        // If reusing an existing non-locked run, clear previous lines & payslips
        if (payrollRun.getId() != null) {
            List<PayrollRunLine> oldLines = payrollRunLineRepository.findByPayrollRunId(payrollRun.getId());
            for (PayrollRunLine line : oldLines) {
                payslipRepository.findByPayrollRunLineId(line.getId()).ifPresent(payslipRepository::delete);
                payrollRunLineRepository.delete(line);
            }
        }
        payrollRun = payrollRunRepository.save(payrollRun);
        loanInstallmentRepository.deleteAll(loanInstallmentRepository.findByPayPeriodAndStatus(periodCode, "PENDING"));
        loanInstallmentRepository.flush();

        // Only people employed for at least one day of the period
        List<Employee> employees = employeeRepository.findAll().stream()
                .filter(e -> employedDays(e, period) > 0)
                .toList();
        int periodDays = period.getEndDate().getDayOfMonth();
        BigDecimal runTotalGross = BigDecimal.ZERO;
        BigDecimal runTotalNet = BigDecimal.ZERO;

        for (Employee emp : employees) {
            BigDecimal fullBasicSalary = emp.getBasicSalary() != null ? emp.getBasicSalary() : BigDecimal.ZERO;

            // Joiners and leavers are paid for the calendar days they were employed
            int employedDays = employedDays(emp, period);
            BigDecimal basicSalary = prorate(fullBasicSalary, employedDays, periodDays);

            // Attendance & No Pay
            Attendance attendance = attendanceRepository.findByEmployeeIdAndPayPeriod(emp.getId(), periodCode)
                    .orElse(null);
            BigDecimal noPayDays = (attendance != null && attendance.getNoPayDays() != null)
                    ? attendance.getNoPayDays()
                    : BigDecimal.ZERO;

            BigDecimal noPayDeduction = strategy.calculateNoPayDeduction(fullBasicSalary, noPayDays, 22, effectiveDate)
                    .min(basicSalary);

            // Overtime
            Overtime overtime = overtimeRepository.findByEmployeeIdAndPayPeriod(emp.getId(), periodCode)
                    .orElse(null);
            BigDecimal otHours = (overtime != null && overtime.getOtHours() != null)
                    ? overtime.getOtHours()
                    : BigDecimal.ZERO;

            BigDecimal otAmount = strategy.calculateOvertime(fullBasicSalary, otHours, effectiveDate);
            if (overtime != null) {
                overtime.setOtAmount(otAmount);
                overtimeRepository.save(overtime);
            }

            // Salary Components (Allowances & Fixed Deductions)
            List<EmployeeSalaryComponent> salaryComponents = salaryComponentRepository
                    .findActiveComponentsForEmployee(emp.getId(), effectiveDate);

            BigDecimal allowances = BigDecimal.ZERO;
            BigDecimal allowancesEpfLiable = BigDecimal.ZERO;
            BigDecimal allowancesTaxable = BigDecimal.ZERO;
            BigDecimal otherFixedDeductions = BigDecimal.ZERO;

            List<PayslipItem> payslipItems = new ArrayList<>();

            // Add Basic Salary Item
            payslipItems.add(PayslipItem.builder()
                    .componentName(employedDays == periodDays
                            ? "Basic Salary"
                            : "Basic Salary (" + employedDays + " of " + periodDays + " days)")
                    .type("EARNING")
                    .amount(basicSalary)
                    .build());

            for (EmployeeSalaryComponent sc : salaryComponents) {
                PayComponent comp = sc.getComponent();
                BigDecimal amount = sc.getAmount();

                if ("EARNING".equalsIgnoreCase(comp.getType())) {
                    amount = prorate(amount, employedDays, periodDays);
                    allowances = allowances.add(amount);
                    if (Boolean.TRUE.equals(comp.getIsEpfLiable())) {
                        allowancesEpfLiable = allowancesEpfLiable.add(amount);
                    }
                    if (Boolean.TRUE.equals(comp.getIsTaxable())) {
                        allowancesTaxable = allowancesTaxable.add(amount);
                    }
                    payslipItems.add(PayslipItem.builder()
                            .componentName(comp.getName())
                            .type("EARNING")
                            .amount(amount)
                            .build());
                } else if ("DEDUCTION".equalsIgnoreCase(comp.getType())) {
                    otherFixedDeductions = otherFixedDeductions.add(amount);
                    payslipItems.add(PayslipItem.builder()
                            .componentName(comp.getName())
                            .type("DEDUCTION")
                            .amount(amount)
                            .build());
                }
            }

            if (otAmount.compareTo(BigDecimal.ZERO) > 0) {
                payslipItems.add(PayslipItem.builder()
                        .componentName("Overtime (" + otHours + " hrs)")
                        .type("EARNING")
                        .amount(otAmount)
                        .build());
            }

            if (noPayDeduction.compareTo(BigDecimal.ZERO) > 0) {
                payslipItems.add(PayslipItem.builder()
                        .componentName("No Pay Deduction (" + noPayDays + " days)")
                        .type("DEDUCTION")
                        .amount(noPayDeduction)
                        .build());
            }

            // EPF Liable Earnings = Basic + EPF Liable Allowances (e.g. BRA) - No Pay Deduction
            BigDecimal epfLiableEarnings = basicSalary.add(allowancesEpfLiable).subtract(noPayDeduction);
            if (epfLiableEarnings.compareTo(BigDecimal.ZERO) < 0) {
                epfLiableEarnings = BigDecimal.ZERO;
            }

            // Taxable Earnings = Basic + Taxable Allowances + OT - No Pay Deduction
            BigDecimal taxableEarnings = basicSalary
                    .add(allowancesTaxable)
                    .add(otAmount)
                    .subtract(noPayDeduction);
            if (taxableEarnings.compareTo(BigDecimal.ZERO) < 0) {
                taxableEarnings = BigDecimal.ZERO;
            }

            // Total Gross Earnings
            BigDecimal grossEarnings = basicSalary
                    .add(allowances)
                    .add(otAmount);

            // Statutory Calculations
            BigDecimal employeeEpf = strategy.calculateEpfEmployee(epfLiableEarnings, effectiveDate);
            BigDecimal employerEpf = strategy.calculateEpfEmployer(epfLiableEarnings, effectiveDate);
            BigDecimal employerEtf = strategy.calculateEtfEmployer(epfLiableEarnings, effectiveDate);
            BigDecimal apitTax = strategy.calculateApit(taxableEarnings, effectiveDate);

            payslipItems.add(PayslipItem.builder()
                    .componentName("EPF Employee (8%)")
                    .type("STATUTORY")
                    .amount(employeeEpf)
                    .build());

            if (apitTax.compareTo(BigDecimal.ZERO) > 0) {
                payslipItems.add(PayslipItem.builder()
                        .componentName("APIT (Income Tax)")
                        .type("STATUTORY")
                        .amount(apitTax)
                        .build());
            }

            payslipItems.add(PayslipItem.builder()
                    .componentName("EPF Employer (12%)")
                    .type("EMPLOYER_CONTRIBUTION")
                    .amount(employerEpf)
                    .build());

            payslipItems.add(PayslipItem.builder()
                    .componentName("ETF Employer (3%)")
                    .type("EMPLOYER_CONTRIBUTION")
                    .amount(employerEtf)
                    .build());

            // Active Loans Installments
            BigDecimal payBeforeLoans = grossEarnings
                    .subtract(noPayDeduction)
                    .subtract(employeeEpf)
                    .subtract(apitTax)
                    .subtract(otherFixedDeductions);
            BigDecimal loanDeductions = BigDecimal.ZERO;
            List<Loan> activeLoans = loanRepository.findByEmployeeIdAndStatus(emp.getId(), "ACTIVE");
            for (Loan loan : activeLoans) {
                if (loan.getCreatedAt().toLocalDate().isAfter(period.getEndDate())) {
                    continue; // issued after this period
                }
                // Never take more than is left of the pay; the rest stays on the loan
                BigDecimal installment = nextInstallment(loan)
                        .min(payBeforeLoans.subtract(loanDeductions).max(BigDecimal.ZERO));
                if (installment.signum() == 0) {
                    continue;
                }
                loanDeductions = loanDeductions.add(installment);

                // Pending until the run is locked, so a recalculation can start over
                loanInstallmentRepository.save(LoanInstallment.builder()
                        .loan(loan)
                        .payPeriod(periodCode)
                        .amount(installment)
                        .status("PENDING")
                        .build());

                payslipItems.add(PayslipItem.builder()
                        .componentName("Loan Deduction")
                        .type("DEDUCTION")
                        .amount(installment)
                        .build());
            }

            // Net Pay = Gross - (No Pay + EPF Employee + APIT Tax + Fixed Deductions + Loans)
            BigDecimal payAfterDeductions = payBeforeLoans.subtract(loanDeductions).setScale(2, RoundingMode.HALF_UP);
            BigDecimal netPay = payAfterDeductions.max(BigDecimal.ZERO);
            BigDecimal shortfall = netPay.subtract(payAfterDeductions);

            // Save Payroll Run Line
            PayrollRunLine line = PayrollRunLine.builder()
                    .payrollRun(payrollRun)
                    .employee(emp)
                    .grossEarnings(grossEarnings.setScale(2, RoundingMode.HALF_UP))
                    .employeeEpf(employeeEpf.setScale(2, RoundingMode.HALF_UP))
                    .apitTax(apitTax.setScale(2, RoundingMode.HALF_UP))
                    .netPay(netPay)
                    .shortfall(shortfall)
                    .basicSalary(fullBasicSalary)
                    .department(emp.getDepartment() != null ? emp.getDepartment().getName() : "")
                    .designation(emp.getDesignation() != null ? emp.getDesignation().getTitle() : "")
                    .epfLiableEarnings(epfLiableEarnings.setScale(2, RoundingMode.HALF_UP))
                    .employerEpf(employerEpf.setScale(2, RoundingMode.HALF_UP))
                    .employerEtf(employerEtf.setScale(2, RoundingMode.HALF_UP))
                    .otherDeductions(noPayDeduction.add(otherFixedDeductions).add(loanDeductions)
                            .setScale(2, RoundingMode.HALF_UP))
                    .build();
            copyBankDetails(line);
            PayrollRunLine savedLine = payrollRunLineRepository.save(line);

            // Generate Payslip
            Payslip payslip = Payslip.builder()
                    .payrollRunLine(savedLine)
                    .employee(emp)
                    .payPeriod(periodCode)
                    .issuedDate(effectiveDate)
                    .build();
            Payslip savedPayslip = payslipRepository.save(payslip);

            for (PayslipItem item : payslipItems) {
                item.setPayslip(savedPayslip);
                payslipItemRepository.save(item);
            }

            runTotalGross = runTotalGross.add(grossEarnings);
            runTotalNet = runTotalNet.add(netPay);
        }

        payrollRun.setStatus("CALCULATED");
        payrollRun.setTotalGross(runTotalGross.setScale(2, RoundingMode.HALF_UP));
        payrollRun.setTotalNet(runTotalNet.setScale(2, RoundingMode.HALF_UP));
        PayrollRun finalRun = payrollRunRepository.save(payrollRun);
        auditLogService.logAction("CALCULATE", "PayrollRun", finalRun.getId());

        return mapToRunResponse(finalRun, employees.size());
    }

    @Override
    // The period is looked up before the locks are held. With MySQL's default isolation everything read
    // afterwards would date from that lookup, and miss a calculation that finished in between.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PayrollRunResponse lockPayroll(Long payrollRunId) {
        // Period first, then run: the same order as calculatePayroll, or the two can deadlock
        payrollRunRepository.findPeriodIdById(payrollRunId).ifPresent(periodRepository::findWithLockById);
        PayrollRun payrollRun = payrollRunRepository.findWithLockById(payrollRunId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run not found with id: " + payrollRunId));

        if ("LOCKED".equalsIgnoreCase(payrollRun.getStatus())) {
            throw new BadRequestException("Payroll run is already locked and immutable.");
        }

        payrollRun.setStatus("LOCKED");
        PayrollRun updated = payrollRunRepository.save(payrollRun);
        auditLogService.logAction("LOCK", "PayrollRun", payrollRunId);

        // Loan recoveries of this period are now final
        String periodCode = updated.getPayrollPeriod().getPeriodCode();
        List<LoanInstallment> recovered = loanInstallmentRepository.findByPayPeriodAndStatus(periodCode, "PENDING");
        recovered.forEach(i -> i.setStatus("DEDUCTED"));
        loanInstallmentRepository.saveAllAndFlush(recovered);
        for (LoanInstallment installment : recovered) {
            Loan loan = installment.getLoan();
            BigDecimal outstanding = outstanding(loan, "DEDUCTED");
            loan.setRemainingInstallments(outstanding.signum() == 0 ? 0 : Math.max(1,
                    outstanding.subtract(ROUNDING_TOLERANCE)
                            .divide(loan.getInstallmentAmount(), 0, RoundingMode.CEILING).intValue()));
            if (outstanding.signum() == 0) {
                loan.setStatus("COMPLETED");
            }
            loanRepository.save(loan);
        }

        // Also lock period
        PayrollPeriod period = updated.getPayrollPeriod();
        if (period != null) {
            period.setStatus("LOCKED");
            periodRepository.save(period);
        }

        // Bank details may have been completed since the calculation
        List<PayrollRunLine> lines = payrollRunLineRepository.findByPayrollRunId(updated.getId());
        lines.forEach(this::copyBankDetails);
        payrollRunLineRepository.saveAll(lines);

        return mapToRunResponse(updated, lines.size());
    }

    @Override
    @Transactional(readOnly = true)
    public PayrollRunResponse getPayrollRun(Long payrollRunId) {
        PayrollRun payrollRun = payrollRunRepository.findById(payrollRunId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run not found with id: " + payrollRunId));
        int count = payrollRunLineRepository.findByPayrollRunId(payrollRun.getId()).size();
        return mapToRunResponse(payrollRun, count);
    }

    @Override
    @Transactional(readOnly = true)
    public PayrollRunResponse getPayrollRunByPeriod(String periodCode) {
        PayrollRun payrollRun = payrollRunRepository.findFirstByPayrollPeriodPeriodCodeOrderByCreatedAtDesc(periodCode)
                .orElseThrow(() -> new ResourceNotFoundException("No payroll run found for period: " + periodCode));
        int count = payrollRunLineRepository.findByPayrollRunId(payrollRun.getId()).size();
        return mapToRunResponse(payrollRun, count);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayrollRunResponse> getAllPayrollRuns() {
        return payrollRunRepository.findAll().stream()
                .map(r -> {
                    int count = payrollRunLineRepository.findByPayrollRunId(r.getId()).size();
                    return mapToRunResponse(r, count);
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayrollRunLineResponse> getPayrollRunLines(Long payrollRunId) {
        return payrollRunLineRepository.findByPayrollRunId(payrollRunId).stream()
                .map(l -> {
                    Employee e = l.getEmployee();
                    return PayrollRunLineResponse.builder()
                            .id(l.getId())
                            .payrollRunId(l.getPayrollRun().getId())
                            .empId(e.getId())
                            .empNo(e.getEmpNo())
                            .employeeName(e.getFirstName() + " " + e.getLastName())
                            .department(l.getDepartment())
                            .designation(l.getDesignation())
                            .basicSalary(l.getBasicSalary())
                            .grossEarnings(l.getGrossEarnings())
                            .epfLiableEarnings(l.getEpfLiableEarnings())
                            .employeeEpf(l.getEmployeeEpf())
                            .employerEpf(l.getEmployerEpf())
                            .employerEtf(l.getEmployerEtf())
                            .otherDeductions(l.getOtherDeductions())
                            .apitTax(l.getApitTax())
                            .netPay(l.getNetPay())
                            .shortfall(l.getShortfall())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public List<PayrollRunLine> getPayableLines(Long payrollRunId) {
        PayrollRun payrollRun = payrollRunRepository.findById(payrollRunId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run not found with id: " + payrollRunId));
        if (!"LOCKED".equalsIgnoreCase(payrollRun.getStatus())) {
            throw new BadRequestException("Lock the payroll run before paying it: a draft can still change");
        }

        List<PayrollRunLine> lines = payrollRunLineRepository.findByPayrollRunId(payrollRunId).stream()
                .filter(l -> l.getNetPay().signum() > 0)
                .toList();
        // Accounts may have been added after the run was locked
        lines.stream().filter(l -> l.getBankAccountNo() == null).forEach(this::copyBankDetails);
        String missing = lines.stream()
                .filter(l -> l.getBankAccountNo() == null)
                .map(l -> l.getEmployee().getEmpNo())
                .collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            throw new BadRequestException("No bank account recorded for: " + missing);
        }
        return lines;
    }

    @Override
    @Transactional
    public BankTransferBatchResponse generateBankTransferBatch(Long payrollRunId) {
        PayrollRun payrollRun = payrollRunRepository.findWithLockById(payrollRunId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run not found with id: " + payrollRunId));

        List<PayrollRunLine> lines = getPayableLines(payrollRunId);
        if (!bankTransferBatchRepository.findByPayrollRunId(payrollRunId).isEmpty()) {
            throw new BadRequestException("A bank transfer batch already exists for this payroll run");
        }
        BigDecimal totalNet = lines.stream()
                .map(PayrollRunLine::getNetPay)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String periodCode = payrollRun.getPayrollPeriod() != null ? payrollRun.getPayrollPeriod().getPeriodCode() : "BATCH";
        String batchName = "SALARY-TRANSFER-" + periodCode;

        BankTransferBatch batch = BankTransferBatch.builder()
                .payrollRun(payrollRun)
                .name(batchName)
                .totalAmount(totalNet)
                .status("GENERATED")
                .build();

        BankTransferBatch saved = bankTransferBatchRepository.save(batch);
        auditLogService.logAction("CREATE", "BankTransferBatch", saved.getId());

        return BankTransferBatchResponse.builder()
                .id(saved.getId())
                .payrollRunId(payrollRun.getId())
                .name(saved.getName())
                .totalAmount(saved.getTotalAmount())
                .status(saved.getStatus())
                .periodCode(periodCode)
                .transactionCount(lines.size())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankTransferBatchResponse> getBankTransferBatches(Long payrollRunId) {
        return bankTransferBatchRepository.findByPayrollRunId(payrollRunId).stream()
                .map(b -> BankTransferBatchResponse.builder()
                        .id(b.getId())
                        .payrollRunId(b.getPayrollRun().getId())
                        .name(b.getName())
                        .totalAmount(b.getTotalAmount())
                        .status(b.getStatus())
                        .periodCode(b.getPayrollRun().getPayrollPeriod().getPeriodCode())
                        .createdAt(b.getCreatedAt())
                        .build())
                .collect(Collectors.toList());
    }

    private void copyBankDetails(PayrollRunLine line) {
        bankDetailRepository.findByEmployeeId(line.getEmployee().getId()).ifPresent(bank -> {
            line.setBankName(bank.getBankName());
            line.setBankBranch(bank.getBranchName());
            line.setBankAccountNo(bank.getAccountNo());
        });
    }

    /** The regular installment, or everything that is left when only rounding cents would remain after it. */
    private BigDecimal nextInstallment(Loan loan) {
        BigDecimal outstanding = outstanding(loan, null);
        BigDecimal afterThis = outstanding.subtract(loan.getInstallmentAmount());
        return afterThis.compareTo(ROUNDING_TOLERANCE) < 0 ? outstanding : loan.getInstallmentAmount();
    }

    /** Loan amount less recorded installments; pending ones of other open periods count unless a status is given. */
    private BigDecimal outstanding(Loan loan, String status) {
        return loanInstallmentRepository.findByLoanId(loan.getId()).stream()
                .filter(i -> status == null || status.equals(i.getStatus()))
                .map(LoanInstallment::getAmount)
                .reduce(loan.getLoanAmount(), BigDecimal::subtract)
                .max(BigDecimal.ZERO);
    }

    private int employedDays(Employee emp, PayrollPeriod period) {
        LocalDate from = emp.getJoinedDate().isAfter(period.getStartDate()) ? emp.getJoinedDate() : period.getStartDate();
        LocalDate to = emp.getLeftDate() != null && emp.getLeftDate().isBefore(period.getEndDate())
                ? emp.getLeftDate() : period.getEndDate();
        return (int) Math.max(0, ChronoUnit.DAYS.between(from, to) + 1);
    }

    private BigDecimal prorate(BigDecimal amount, int employedDays, int periodDays) {
        return employedDays == periodDays ? amount
                : amount.multiply(BigDecimal.valueOf(employedDays))
                        .divide(BigDecimal.valueOf(periodDays), 2, RoundingMode.HALF_UP);
    }

    private PayrollRunResponse mapToRunResponse(PayrollRun run, int empCount) {
        return PayrollRunResponse.builder()
                .id(run.getId())
                .payrollPeriodId(run.getPayrollPeriod() != null ? run.getPayrollPeriod().getId() : null)
                .periodCode(run.getPayrollPeriod() != null ? run.getPayrollPeriod().getPeriodCode() : "")
                .status(run.getStatus())
                .totalGross(run.getTotalGross())
                .totalNet(run.getTotalNet())
                .employeeCount(empCount)
                .createdAt(run.getCreatedAt())
                .createdBy(run.getCreatedBy())
                .build();
    }
}
