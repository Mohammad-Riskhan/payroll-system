package com.payroll.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceDto {
    private Long id;
    @NotNull(message = "Employee ID is required")
    private Long empId;
    private String empNo;
    private String employeeName;
    @NotBlank(message = "Pay period is required")
    @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "Pay period must look like 2026-10")
    private String payPeriod;
    @NotNull(message = "Worked days is required")
    @DecimalMin(value = "0.00", message = "Worked days must be non-negative")
    private BigDecimal workedDays;
    private BigDecimal noPayDays;
}
