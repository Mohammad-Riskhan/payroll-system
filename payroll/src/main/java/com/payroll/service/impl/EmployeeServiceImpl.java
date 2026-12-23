package com.payroll.service.impl;

import com.payroll.common.BadRequestException;
import com.payroll.common.ResourceNotFoundException;
import com.payroll.dto.BankDetailDto;
import com.payroll.dto.EmployeeLoginRequest;
import com.payroll.dto.EmployeeRequest;
import com.payroll.dto.EmployeeResponse;
import com.payroll.dto.EmployeeSalaryComponentDto;
import com.payroll.entity.*;
import com.payroll.repository.*;
import com.payroll.service.AuditLogService;
import com.payroll.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

    /** Amounts the payroll engine works out itself; assigning them as well would count them twice. */
    private static final Set<String> ENGINE_COMPONENTS = Set.of("BASIC", "OVERTIME", "NO_PAY", "LOAN_INSTALLMENT");

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final DesignationRepository designationRepository;
    private final EmployeeBankDetailRepository bankDetailRepository;
    private final PayComponentRepository payComponentRepository;
    private final EmployeeSalaryComponentRepository salaryComponentRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeResponse> getAllEmployees() {
        return employeeRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeById(Long id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
        return mapToResponse(employee);
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeByEmpNo(String empNo) {
        Employee employee = employeeRepository.findByEmpNo(empNo)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with empNo: " + empNo));
        return mapToResponse(employee);
    }

    @Override
    @Transactional
    public EmployeeResponse createEmployee(EmployeeRequest request) {
        if (employeeRepository.existsByEmpNo(request.getEmpNo())) {
            throw new BadRequestException("Employee number already exists: " + request.getEmpNo());
        }
        String nic = normalizeNic(request.getNic());
        if (employeeRepository.existsByNic(nic)) {
            throw new BadRequestException("Employee with NIC already exists: " + nic);
        }

        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found with id: " + request.getDepartmentId()));

        Designation designation = designationRepository.findById(request.getDesignationId())
                .orElseThrow(() -> new ResourceNotFoundException("Designation not found with id: " + request.getDesignationId()));

        Employee employee = Employee.builder()
                .empNo(request.getEmpNo().trim())
                .firstName(request.getFirstName().trim())
                .lastName(request.getLastName().trim())
                .nic(nic)
                .joinedDate(request.getJoinedDate())
                .department(department)
                .designation(designation)
                .basicSalary(request.getBasicSalary())
                .build();

        Employee saved = employeeRepository.save(employee);
        auditLogService.logAction("CREATE", "Employee", saved.getId());

        if (request.getBankName() != null && !request.getBankName().isBlank()) {
            EmployeeBankDetail bankDetail = EmployeeBankDetail.builder()
                    .employee(saved)
                    .bankName(request.getBankName())
                    .branchName(request.getBranchName())
                    .accountNo(request.getAccountNo())
                    .build();
            bankDetailRepository.save(bankDetail);
        }

        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public EmployeeResponse updateEmployee(Long id, EmployeeRequest request) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));

        Department department = departmentRepository.findById(request.getDepartmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found with id: " + request.getDepartmentId()));

        Designation designation = designationRepository.findById(request.getDesignationId())
                .orElseThrow(() -> new ResourceNotFoundException("Designation not found with id: " + request.getDesignationId()));

        String nic = normalizeNic(request.getNic());
        if (!nic.equals(employee.getNic()) && employeeRepository.existsByNic(nic)) {
            throw new BadRequestException("Employee with NIC already exists: " + nic);
        }

        employee.setFirstName(request.getFirstName().trim());
        employee.setLastName(request.getLastName().trim());
        employee.setNic(nic);
        employee.setJoinedDate(request.getJoinedDate());
        employee.setDepartment(department);
        employee.setDesignation(designation);
        employee.setBasicSalary(request.getBasicSalary());

        Employee updated = employeeRepository.save(employee);
        auditLogService.logAction("UPDATE", "Employee", id);

        if (request.getBankName() != null && !request.getBankName().isBlank()) {
            EmployeeBankDetail bankDetail = bankDetailRepository.findByEmployeeId(id)
                    .orElse(EmployeeBankDetail.builder().employee(updated).build());
            bankDetail.setBankName(request.getBankName());
            bankDetail.setBranchName(request.getBranchName());
            bankDetail.setAccountNo(request.getAccountNo());
            bankDetailRepository.save(bankDetail);
        }

        return mapToResponse(updated);
    }

    @Override
    @Transactional
    public EmployeeResponse deactivateEmployee(Long id, LocalDate leftDate) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
        LocalDate lastDay = leftDate != null ? leftDate : LocalDate.now();
        if (lastDay.isBefore(employee.getJoinedDate())) {
            throw new BadRequestException("Last working day cannot be before the joined date");
        }
        employee.setLeftDate(lastDay);
        auditLogService.logAction("DEACTIVATE", "Employee", id);
        return mapToResponse(employeeRepository.save(employee));
    }

    @Override
    @Transactional
    public EmployeeResponse reactivateEmployee(Long id) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
        employee.setLeftDate(null);
        auditLogService.logAction("REACTIVATE", "Employee", id);
        return mapToResponse(employeeRepository.save(employee));
    }

    @Override
    @Transactional
    public EmployeeResponse createLogin(Long id, EmployeeLoginRequest request) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found with id: " + id));
        if (userRepository.findByEmployeeId(id).isPresent()) {
            throw new BadRequestException("Employee " + employee.getEmpNo() + " already has a login");
        }
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new BadRequestException("Username is already taken: " + request.getUsername());
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email is already in use: " + request.getEmail());
        }
        Role role = roleRepository.findByName("ROLE_EMPLOYEE")
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: ROLE_EMPLOYEE"));

        User user = userRepository.save(User.builder()
                .username(request.getUsername())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .employee(employee)
                .roles(new HashSet<>(Set.of(role)))
                .build());
        auditLogService.logAction("CREATE", "User", user.getId());
        return mapToResponse(employee);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeSalaryComponentDto> getSalaryComponents(Long empId) {
        return salaryComponentRepository.findByEmployeeId(empId).stream()
                .map(c -> EmployeeSalaryComponentDto.builder()
                        .id(c.getId())
                        .empId(c.getEmployee().getId())
                        .componentId(c.getComponent().getId())
                        .componentCode(c.getComponent().getCode())
                        .componentName(c.getComponent().getName())
                        .componentType(c.getComponent().getType())
                        .isTaxable(c.getComponent().getIsTaxable())
                        .isEpfLiable(c.getComponent().getIsEpfLiable())
                        .amount(c.getAmount())
                        .effectiveFrom(c.getEffectiveFrom())
                        .effectiveTo(c.getEffectiveTo())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public EmployeeSalaryComponentDto addSalaryComponent(EmployeeSalaryComponentDto dto) {
        Employee employee = employeeRepository.findById(dto.getEmpId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + dto.getEmpId()));
        PayComponent payComponent = payComponentRepository.findById(dto.getComponentId())
                .orElseThrow(() -> new ResourceNotFoundException("Component not found: " + dto.getComponentId()));
        if (ENGINE_COMPONENTS.contains(payComponent.getCode()) || "STATUTORY_DEDUCTION".equals(payComponent.getType())) {
            throw new BadRequestException(payComponent.getName() + " is calculated by the payroll engine and cannot be assigned");
        }

        EmployeeSalaryComponent component = EmployeeSalaryComponent.builder()
                .employee(employee)
                .component(payComponent)
                .amount(dto.getAmount())
                .effectiveFrom(dto.getEffectiveFrom())
                .effectiveTo(dto.getEffectiveTo())
                .build();

        EmployeeSalaryComponent saved = salaryComponentRepository.save(component);
        auditLogService.logAction("CREATE", "SalaryComponent", saved.getId());
        dto.setId(saved.getId());
        dto.setComponentCode(payComponent.getCode());
        dto.setComponentName(payComponent.getName());
        dto.setComponentType(payComponent.getType());
        dto.setIsTaxable(payComponent.getIsTaxable());
        dto.setIsEpfLiable(payComponent.getIsEpfLiable());
        return dto;
    }

    @Override
    @Transactional
    public void removeSalaryComponent(Long id) {
        salaryComponentRepository.deleteById(id);
        auditLogService.logAction("DELETE", "SalaryComponent", id);
    }

    private String normalizeNic(String nic) {
        return nic.trim().toUpperCase();
    }

    private EmployeeResponse mapToResponse(Employee emp) {
        BankDetailDto bankDto = bankDetailRepository.findByEmployeeId(emp.getId())
                .map(b -> BankDetailDto.builder()
                        .bankName(b.getBankName())
                        .branchName(b.getBranchName())
                        .accountNo(b.getAccountNo())
                        .build())
                .orElse(null);

        return EmployeeResponse.builder()
                .id(emp.getId())
                .empNo(emp.getEmpNo())
                .firstName(emp.getFirstName())
                .lastName(emp.getLastName())
                .nic(emp.getNic())
                .joinedDate(emp.getJoinedDate())
                .leftDate(emp.getLeftDate())
                .active(emp.getLeftDate() == null || !emp.getLeftDate().isBefore(LocalDate.now()))
                .departmentId(emp.getDepartment() != null ? emp.getDepartment().getId() : null)
                .departmentName(emp.getDepartment() != null ? emp.getDepartment().getName() : "")
                .designationId(emp.getDesignation() != null ? emp.getDesignation().getId() : null)
                .designationTitle(emp.getDesignation() != null ? emp.getDesignation().getTitle() : "")
                .basicSalary(emp.getBasicSalary())
                .bankDetail(bankDto)
                .loginUsername(userRepository.findByEmployeeId(emp.getId()).map(User::getUsername).orElse(null))
                .build();
    }
}
