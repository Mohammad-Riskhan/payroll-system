package com.payroll.service.impl;

import com.payroll.common.ResourceNotFoundException;
import com.payroll.dto.EPFCFormReportDto;
import com.payroll.dto.PayslipItemDto;
import com.payroll.dto.PayslipResponse;
import com.payroll.entity.*;
import com.payroll.repository.*;
import com.payroll.service.ReportingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportingServiceImpl implements ReportingService {

    private final CompanyRepository companyRepository;
    private final PayslipRepository payslipRepository;
    private final PayrollRunRepository payrollRunRepository;
    private final PayrollRunLineRepository payrollRunLineRepository;
    private final EmployeeBankDetailRepository bankDetailRepository;

    @Override
    @Transactional(readOnly = true)
    public EPFCFormReportDto generateEPFCForm(String periodCode) {
        Company company = companyRepository.findAll().stream().findFirst()
                .orElse(Company.builder()
                        .name("Lanka Precision Technologies (Pvt) Ltd")
                        .epfRegistrationNo("EPF/COL/98765")
                        .build());

        List<Payslip> payslips = payslipRepository.findByPayPeriod(periodCode);
        if (payslips.isEmpty()) {
            throw new ResourceNotFoundException("No payroll data found for period: " + periodCode);
        }

        List<EPFCFormReportDto.EPFRecordDto> records = new ArrayList<>();
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalEmpEpf = BigDecimal.ZERO;
        BigDecimal totalEmplrEpf = BigDecimal.ZERO;

        for (Payslip payslip : payslips) {
            Employee emp = payslip.getEmployee();
            PayrollRunLine line = payslip.getPayrollRunLine();

            BigDecimal empEpf = line.getEmployeeEpf();
            BigDecimal emplrEpf = line.getEmployerEpf();
            BigDecimal totalEpf = empEpf.add(emplrEpf);
            BigDecimal epfLiable = line.getEpfLiableEarnings();

            records.add(EPFCFormReportDto.EPFRecordDto.builder()
                    .empNo(emp.getEmpNo())
                    .employeeName(emp.getFirstName() + " " + emp.getLastName())
                    .nic(emp.getNic())
                    .epfLiableEarnings(epfLiable)
                    .employeeEpf8(empEpf)
                    .employerEpf12(emplrEpf)
                    .totalEpf20(totalEpf)
                    .build());

            totalGross = totalGross.add(epfLiable);
            totalEmpEpf = totalEmpEpf.add(empEpf);
            totalEmplrEpf = totalEmplrEpf.add(emplrEpf);
        }

        return EPFCFormReportDto.builder()
                .companyName(company.getName())
                .epfRegistrationNo(company.getEpfRegistrationNo())
                .periodCode(periodCode)
                .records(records)
                .totalGrossForEpf(totalGross)
                .totalEmployeeContribution(totalEmpEpf)
                .totalEmployerContribution(totalEmplrEpf)
                .grandTotalContribution(totalEmpEpf.add(totalEmplrEpf))
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PayslipResponse getPayslipForEmployee(Long empId, String periodCode) {
        Payslip payslip = payslipRepository.findByEmployeeIdAndPayPeriod(empId, periodCode)
                .orElseThrow(() -> new ResourceNotFoundException("Payslip not found for employee id " + empId + " and period " + periodCode));

        return mapToPayslipResponse(payslip);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PayslipResponse> getAllPayslipsForPeriod(String periodCode) {
        return payslipRepository.findByPayPeriod(periodCode).stream()
                .map(this::mapToPayslipResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public String generateBankTransferCsv(Long payrollRunId) {
        PayrollRun run = payrollRunRepository.findById(payrollRunId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run not found with id: " + payrollRunId));

        List<PayrollRunLine> lines = payrollRunLineRepository.findByPayrollRunId(payrollRunId);

        StringBuilder csv = new StringBuilder();
        csv.append("Beneficiary Name,Account Number,Bank Name,Branch Name,NIC,Net Amount (LKR),Reference\n");

        for (PayrollRunLine line : lines) {
            Employee emp = line.getEmployee();
            EmployeeBankDetail bank = bankDetailRepository.findByEmployeeId(emp.getId()).orElse(null);

            String bankName = bank != null ? bank.getBankName() : "N/A";
            String branchName = bank != null ? bank.getBranchName() : "N/A";
            String accountNo = bank != null ? bank.getAccountNo() : "N/A";
            String period = run.getPayrollPeriod() != null ? run.getPayrollPeriod().getPeriodCode() : "";

            csv.append("\"").append(emp.getFirstName()).append(" ").append(emp.getLastName()).append("\",")
                    .append("\"").append(accountNo).append("\",")
                    .append("\"").append(bankName).append("\",")
                    .append("\"").append(branchName).append("\",")
                    .append("\"").append(emp.getNic()).append("\",")
                    .append(line.getNetPay().toPlainString()).append(",")
                    .append("\"SALARY-").append(period).append("-").append(emp.getEmpNo()).append("\"\n");
        }

        return csv.toString();
    }

    private PayslipResponse mapToPayslipResponse(Payslip payslip) {
        Employee emp = payslip.getEmployee();
        PayrollRunLine line = payslip.getPayrollRunLine();

        Map<String, List<PayslipItem>> grouped = payslip.getItems().stream()
                .collect(Collectors.groupingBy(PayslipItem::getType));

        List<PayslipItemDto> earnings = grouped.getOrDefault("EARNING", List.of()).stream()
                .map(i -> new PayslipItemDto(i.getComponentName(), i.getType(), i.getAmount()))
                .collect(Collectors.toList());

        List<PayslipItemDto> deductions = new ArrayList<>();
        grouped.getOrDefault("DEDUCTION", List.of()).forEach(i ->
                deductions.add(new PayslipItemDto(i.getComponentName(), i.getType(), i.getAmount())));
        grouped.getOrDefault("STATUTORY", List.of()).forEach(i ->
                deductions.add(new PayslipItemDto(i.getComponentName(), i.getType(), i.getAmount())));

        List<PayslipItemDto> employerContributions = grouped.getOrDefault("EMPLOYER_CONTRIBUTION", List.of()).stream()
                .map(i -> new PayslipItemDto(i.getComponentName(), i.getType(), i.getAmount()))
                .collect(Collectors.toList());

        BigDecimal totalDeductions = deductions.stream()
                .map(PayslipItemDto::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return PayslipResponse.builder()
                .id(payslip.getId())
                .empId(emp.getId())
                .empNo(emp.getEmpNo())
                .employeeName(emp.getFirstName() + " " + emp.getLastName())
                .department(line.getDepartment())
                .designation(line.getDesignation())
                .nic(emp.getNic())
                .bankName(line.getBankName())
                .branchName(line.getBankBranch())
                .accountNo(line.getBankAccountNo())
                .payPeriod(payslip.getPayPeriod())
                .issuedDate(payslip.getIssuedDate())
                .basicSalary(line.getBasicSalary())
                .grossEarnings(line.getGrossEarnings())
                .employeeEpf(line.getEmployeeEpf())
                .apitTax(line.getApitTax())
                .totalDeductions(totalDeductions)
                .netPay(line.getNetPay())
                .employerEpf(line.getEmployerEpf())
                .employerEtf(line.getEmployerEtf())
                .earnings(earnings)
                .deductions(deductions)
                .employerContributions(employerContributions)
                .build();
    }
}
