package com.payroll.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.stream.Stream;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmployeeRequest {

    @NotBlank(message = "Employee number is required")
    private String empNo;

    @NotBlank(message = "First name is required")
    private String firstName;

    @NotBlank(message = "Last name is required")
    private String lastName;

    @NotBlank(message = "NIC is required")
    @Pattern(regexp = "\\s*(\\d{9}[VvXx]|\\d{12})\\s*", message = "NIC must be 9 digits and V or X, or 12 digits")
    private String nic;

    @NotNull(message = "Joined date is required")
    private LocalDate joinedDate;

    @NotNull(message = "Department ID is required")
    private Long departmentId;

    @NotNull(message = "Designation ID is required")
    private Long designationId;

    @NotNull(message = "Basic salary is required")
    @DecimalMin(value = "0.00", message = "Basic salary must be non-negative")
    @Digits(integer = 10, fraction = 2, message = "Amount is too large or has more than 2 decimals")
    private BigDecimal basicSalary;

    private String bankName;
    private String branchName;
    private String accountNo;

    @JsonIgnore
    @AssertTrue(message = "Enter the bank name, branch and account number, or none of them")
    public boolean isBankDetailComplete() {
        long given = Stream.of(bankName, branchName, accountNo).filter(v -> v != null && !v.isBlank()).count();
        return given == 0 || given == 3;
    }
}
