package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PayrollCalculationTests extends IntegrationTestBase {

    private long calculate(String period) throws Exception {
        return data(post("payrollofficer", "/payroll/calculate", "{'periodCode':'" + period + "'}")
                .andExpect(status().isOk())).path("id").asLong();
    }

    private JsonNode line(long runId, String empNo) throws Exception {
        for (JsonNode line : data(get("admin", "/payroll/runs/" + runId + "/lines"))) {
            if (empNo.equals(line.path("empNo").asText())) {
                return line;
            }
        }
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static void assertAmount(String expected, JsonNode node, String field) {
        assertEquals(0, new BigDecimal(expected).compareTo(node.path(field).decimalValue()),
                field + " expected " + expected + " but was " + node.path(field));
    }

    private void addComponent(String empNo, String code, String amount, String from, String to) {
        jdbc.update("INSERT INTO employee_salary_components (emp_id, component_id, amount, effective_from, effective_to) "
                + "VALUES (?, (SELECT id FROM pay_components WHERE code = ?), ?, ?, ?)",
                employeeId(empNo), code, amount, from, to);
    }

    @Test
    @DisplayName("A non-taxable allowance is paid in full without EPF or APIT")
    void nonTaxableAllowanceIsPaid() throws Exception {
        JsonNode before = line(calculate("2026-10"), "EMP001");
        addComponent("EMP001", "TAX_ADJUSTMENT", "2500.00", "2026-10-01", "2026-10-31");
        JsonNode after = line(calculate("2026-10"), "EMP001");

        assertAmount("387500.00", after, "grossEarnings");
        assertAmount(before.path("employeeEpf").asText(), after, "employeeEpf");
        assertAmount(before.path("apitTax").asText(), after, "apitTax");
        assertAmount(before.path("netPay").decimalValue().add(new BigDecimal("2500")).toPlainString(), after, "netPay");

        // One-off: the adjustment ends with its month
        assertAmount("385000.00", line(calculate("2026-11"), "EMP001"), "grossEarnings");
    }

    @Test
    @DisplayName("Amounts the engine calculates cannot also be assigned as components")
    void engineComponentsCannotBeAssigned() throws Exception {
        for (String code : new String[]{"BASIC", "OVERTIME", "NO_PAY", "LOAN_INSTALLMENT", "EPF_EMPLOYEE", "APIT_TAX"}) {
            Long id = jdbc.queryForObject("SELECT id FROM pay_components WHERE code = ?", Long.class, code);
            post("hrmanager", "/employees/" + employeeId("EMP001") + "/salary-components",
                    "{'componentId':" + id + ",'amount':100,'effectiveFrom':'2026-01-01'}")
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("APIT uses the bands in force in the payroll period")
    void apitFollowsPeriod() throws Exception {
        assertAmount("44600.00", line(calculate("2026-10"), "EMP001"), "apitTax");
        assertAmount("47100.00", line(calculate("2025-03"), "EMP001"), "apitTax");
    }
}
