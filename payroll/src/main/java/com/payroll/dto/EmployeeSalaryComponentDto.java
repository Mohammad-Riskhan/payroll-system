package com.payroll.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.DecimalMin;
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
public class EmployeeSalaryComponentDto {
    private Long id;
    /** Taken from the URL, so it is not required in the request body. */
    private Long empId;
    @NotNull(message = "Component ID is required")
    private Long componentId;
    private String componentCode;
    private String componentName;
    private String componentType;
    private Boolean isTaxable;
    private Boolean isEpfLiable;
    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.00", message = "Amount must be non-negative")
    @Digits(integer = 10, fraction = 2, message = "Amount is too large or has more than 2 decimals")
    private BigDecimal amount;
    @NotNull(message = "Effective from date is required")
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;

    @JsonIgnore
    @AssertTrue(message = "Effective to date cannot be before the effective from date")
    public boolean isDateRangeValid() {
        return effectiveFrom == null || effectiveTo == null || !effectiveTo.isBefore(effectiveFrom);
    }
}
