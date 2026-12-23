package com.payroll.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PayrollRunRequest {
    @NotBlank(message = "Period code is required (e.g. 2026-10)")
    @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "Period must look like 2026-10")
    private String periodCode;
}
