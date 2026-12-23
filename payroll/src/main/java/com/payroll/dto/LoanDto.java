package com.payroll.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanDto {
    private Long id;
    @NotNull(message = "Employee ID is required")
    private Long empId;
    private String empNo;
    private String employeeName;
    @NotNull(message = "Loan amount is required")
    @DecimalMin(value = "0.01", message = "Loan amount must be positive")
    @Digits(integer = 10, fraction = 2, message = "Amount is too large or has more than 2 decimals")
    private BigDecimal loanAmount;
    @NotNull(message = "Installment amount is required")
    @DecimalMin(value = "0.01", message = "Installment amount must be positive")
    @Digits(integer = 10, fraction = 2, message = "Amount is too large or has more than 2 decimals")
    private BigDecimal installmentAmount;
    @NotNull(message = "Total installments is required")
    @Min(value = 1, message = "At least one installment is required")
    @Max(value = 60, message = "At most 60 installments are allowed")
    private Integer totalInstallments;
    private Integer remainingInstallments;
    private String status;
}
