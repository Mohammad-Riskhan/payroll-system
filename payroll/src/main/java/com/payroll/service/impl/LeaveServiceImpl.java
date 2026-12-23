package com.payroll.service.impl;

import com.payroll.common.BadRequestException;
import com.payroll.common.ResourceNotFoundException;
import com.payroll.dto.LeaveBalanceDto;
import com.payroll.dto.LeaveRequestDto;
import com.payroll.dto.LeaveTypeDto;
import com.payroll.entity.Employee;
import com.payroll.entity.LeaveBalance;
import com.payroll.entity.LeaveRequest;
import com.payroll.entity.LeaveType;
import com.payroll.repository.EmployeeRepository;
import com.payroll.repository.LeaveBalanceRepository;
import com.payroll.repository.LeaveRequestRepository;
import com.payroll.repository.LeaveTypeRepository;
import com.payroll.service.AuditLogService;
import com.payroll.service.LeaveService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LeaveServiceImpl implements LeaveService {

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<LeaveTypeDto> getAllLeaveTypes() {
        return leaveTypeRepository.findAll().stream()
                .map(lt -> LeaveTypeDto.builder()
                        .id(lt.getId())
                        .name(lt.getName())
                        .maxDaysPerYear(lt.getMaxDaysPerYear())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveBalanceDto> getLeaveBalances(Long empId, Integer year) {
        Employee employee = employeeRepository.findById(empId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + empId));

        // A balance is only stored once leave is approved; until then the full allowance is left
        Map<Long, LeaveBalance> stored = leaveBalanceRepository.findByEmployeeIdAndYear(empId, year).stream()
                .collect(Collectors.toMap(b -> b.getLeaveType().getId(), Function.identity()));

        return leaveTypeRepository.findAll().stream()
                .map(type -> stored.getOrDefault(type.getId(), newBalance(employee, type, year)))
                .map(b -> LeaveBalanceDto.builder()
                        .id(b.getId())
                        .empId(b.getEmployee().getId())
                        .empNo(b.getEmployee().getEmpNo())
                        .employeeName(b.getEmployee().getFirstName() + " " + b.getEmployee().getLastName())
                        .leaveTypeId(b.getLeaveType().getId())
                        .leaveTypeName(b.getLeaveType().getName())
                        .year(b.getYear())
                        .allocatedDays(b.getAllocatedDays())
                        .usedDays(b.getUsedDays())
                        .remainingDays(b.getAllocatedDays().subtract(b.getUsedDays()))
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public LeaveRequestDto applyLeave(LeaveRequestDto dto) {
        if (dto.getEndDate().isBefore(dto.getStartDate())) {
            throw new BadRequestException("End date cannot be before start date");
        }
        if (dto.getStartDate().getYear() != dto.getEndDate().getYear()) {
            throw new BadRequestException("Leave across two years needs one request per year");
        }

        // Locked so that two requests for the same days cannot both pass the overlap check
        Employee employee = employeeRepository.findWithLockById(dto.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + dto.getEmpId()));

        LeaveType leaveType = leaveTypeRepository.findById(dto.getLeaveTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found with id: " + dto.getLeaveTypeId()));

        LeaveRequest leaveRequest = LeaveRequest.builder()
                .employee(employee)
                .leaveType(leaveType)
                .startDate(dto.getStartDate())
                .endDate(dto.getEndDate())
                .status("PENDING")
                .build();

        if (leaveRequestRepository.existsByEmployeeIdAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                employee.getId(), List.of("PENDING", "APPROVED"), dto.getEndDate(), dto.getStartDate())) {
            throw new BadRequestException("The employee already has leave requested or approved on some of these days");
        }
        requireEnoughBalance(leaveRequest);

        LeaveRequest saved = leaveRequestRepository.save(leaveRequest);
        auditLogService.logAction("CREATE", "LeaveRequest", saved.getId());
        return mapToDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveRequestDto> getAllLeaveRequests(String status) {
        List<LeaveRequest> requests = (status != null && !status.isBlank())
                ? leaveRequestRepository.findByStatusOrderByStartDateDesc(status.toUpperCase())
                : leaveRequestRepository.findAll();

        return requests.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeaveRequestDto> getEmployeeLeaveRequests(Long empId) {
        return leaveRequestRepository.findByEmployeeIdOrderByStartDateDesc(empId).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public LeaveRequestDto updateLeaveStatus(Long id, String status) {
        LeaveRequest request = leaveRequestRepository.findWithLockById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found with id: " + id));

        String oldStatus = request.getStatus();
        String newStatus = status.toUpperCase();
        boolean decision = "PENDING".equals(oldStatus) && List.of("APPROVED", "REJECTED").contains(newStatus);
        boolean cancellation = "APPROVED".equals(oldStatus) && "REJECTED".equals(newStatus);
        if (!decision && !cancellation) {
            throw new BadRequestException("A leave request cannot change from " + oldStatus + " to " + newStatus);
        }

        if ("APPROVED".equals(newStatus)) {
            LeaveBalance balance = requireEnoughBalance(request);
            balance.setUsedDays(balance.getUsedDays().add(leaveDays(request)));
            leaveBalanceRepository.save(balance);
        } else if (cancellation) {
            LeaveBalance balance = balanceFor(request);
            balance.setUsedDays(balance.getUsedDays().subtract(leaveDays(request)).max(BigDecimal.ZERO));
            leaveBalanceRepository.save(balance);
        }

        request.setStatus(newStatus);
        LeaveRequest updated = leaveRequestRepository.save(request);
        auditLogService.logAction(newStatus, "LeaveRequest", id);
        return mapToDto(updated);
    }

    private BigDecimal leaveDays(LeaveRequest request) {
        return BigDecimal.valueOf(ChronoUnit.DAYS.between(request.getStartDate(), request.getEndDate()) + 1);
    }

    private LeaveBalance balanceFor(LeaveRequest request) {
        Employee employee = request.getEmployee();
        LeaveType type = request.getLeaveType();
        int year = request.getStartDate().getYear();
        return leaveBalanceRepository.findWithLockByEmployeeIdAndLeaveTypeIdAndYear(employee.getId(), type.getId(), year)
                .orElseGet(() -> newBalance(employee, type, year));
    }

    private LeaveBalance requireEnoughBalance(LeaveRequest request) {
        LeaveBalance balance = balanceFor(request);
        BigDecimal remaining = balance.getAllocatedDays().subtract(balance.getUsedDays());
        if (leaveDays(request).compareTo(remaining) > 0) {
            throw new BadRequestException("Only " + remaining.stripTrailingZeros().toPlainString() + " days of "
                    + request.getLeaveType().getName() + " remain; the request is for " + leaveDays(request) + " days");
        }
        return balance;
    }

    private LeaveBalance newBalance(Employee employee, LeaveType type, int year) {
        return LeaveBalance.builder()
                .employee(employee)
                .leaveType(type)
                .year(year)
                .allocatedDays(new BigDecimal(type.getMaxDaysPerYear()))
                .usedDays(BigDecimal.ZERO)
                .build();
    }

    private LeaveRequestDto mapToDto(LeaveRequest r) {
        return LeaveRequestDto.builder()
                .id(r.getId())
                .empId(r.getEmployee().getId())
                .empNo(r.getEmployee().getEmpNo())
                .employeeName(r.getEmployee().getFirstName() + " " + r.getEmployee().getLastName())
                .leaveTypeId(r.getLeaveType().getId())
                .leaveTypeName(r.getLeaveType().getName())
                .startDate(r.getStartDate())
                .endDate(r.getEndDate())
                .status(r.getStatus())
                .build();
    }
}
