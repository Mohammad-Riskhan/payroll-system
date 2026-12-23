package com.payroll.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import com.fasterxml.jackson.annotation.JsonIgnore;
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
public class StatutoryRuleDto {
    private Long id;
    @NotBlank(message = "Rule type is required")
    private String ruleType;
    @NotNull(message = "Rate or slab value is required")
    @DecimalMin(value = "0.00", message = "Rate or slab value must be non-negative")
    private BigDecimal rateOrSlabValue;
    @NotNull(message = "Effective from date is required")
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;

    @JsonIgnore
    @AssertTrue(message = "Effective to date cannot be before the effective from date")
    public boolean isDateRangeValid() {
        return effectiveFrom == null || effectiveTo == null || !effectiveTo.isBefore(effectiveFrom);
    }
}
