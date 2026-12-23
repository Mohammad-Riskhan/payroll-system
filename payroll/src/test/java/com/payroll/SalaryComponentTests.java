package com.payroll;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SalaryComponentTests extends IntegrationTestBase {

    protected long componentId(String code) {
        return jdbc.queryForObject("SELECT id FROM pay_components WHERE code = ?", Long.class, code);
    }

    @Test
    @DisplayName("A component can be assigned with the body the screen sends (no empId)")
    void assignWithoutEmployeeIdInBody() throws Exception {
        long emp = employeeId("EMP003");
        post("hrmanager", "/employees/" + emp + "/salary-components",
                "{'componentId':%d,'amount':5000,'effectiveFrom':'2026-01-01'}".formatted(componentId("FIXED_ALLOWANCE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.empId").value(emp));
    }

    @Test
    @DisplayName("The component list tells whether a component is taxable and EPF liable")
    void listExposesFlags() throws Exception {
        get("hrmanager", "/employees/" + employeeId("EMP003") + "/salary-components")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].componentCode").value("BRA"))
                .andExpect(jsonPath("$.data[0].isEpfLiable").value(true))
                .andExpect(jsonPath("$.data[0].isTaxable").value(true));
    }
}
