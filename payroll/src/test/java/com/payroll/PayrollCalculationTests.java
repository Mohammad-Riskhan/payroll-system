package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
    @DisplayName("Joiners and leavers are paid only for the days they were employed")
    void joinersAndLeavers() throws Exception {
        jdbc.update("UPDATE employees SET joined_date = '2026-10-17' WHERE emp_no = 'EMP002'"); // 15 of 31 days
        jdbc.update("UPDATE employees SET joined_date = '2026-11-01' WHERE emp_no = 'EMP003'");
        call("admin", HttpMethod.DELETE, "/employees/" + employeeId("EMP001") + "?leftDate=2026-10-31", null)
                .andExpect(status().isOk());

        long october = calculate("2026-10");
        // 180,000 + 10,000 + 15,000 at 15/31, each payslip line rounded: 87,096.77 + 4,838.71 + 7,258.06
        assertAmount("99193.54", line(october, "EMP002"), "grossEarnings");
        assertTrue(line(october, "EMP003").isMissingNode(), "not yet joined");
        assertAmount("385000.00", line(october, "EMP001"), "grossEarnings"); // left on the last day

        long november = calculate("2026-11");
        assertTrue(line(november, "EMP001").isMissingNode(), "already left");
        assertAmount("230000.00", line(november, "EMP003"), "grossEarnings");
    }

    @Test
    @DisplayName("Deactivating keeps the employee and can be undone")
    void deactivateAndReactivate() throws Exception {
        String path = "/employees/" + employeeId("EMP001");
        call("hrmanager", HttpMethod.DELETE, path, null).andExpect(status().isForbidden());
        call("admin", HttpMethod.DELETE, path + "?leftDate=2020-01-01", null).andExpect(status().isBadRequest());
        call("admin", HttpMethod.DELETE, path + "?leftDate=2026-06-30", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(false));
        post("admin", path + "/reactivate", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.active").value(true));
    }

    private JsonNode loan(String empNo) throws Exception {
        return data(get("hrmanager", "/loans/employee/" + employeeId(empNo))).get(0);
    }

    private void lock(long runId) throws Exception {
        post("payrollofficer", "/payroll/" + runId + "/lock", null).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A loan is recovered exactly once, however often payroll is recalculated")
    void loanIsRecoveredOnce() throws Exception {
        YearMonth first = YearMonth.now();
        String net = line(calculate(first.toString()), "EMP001").path("netPay").asText();
        post("hrmanager", "/loans", "{'empId':" + employeeId("EMP001")
                + ",'loanAmount':20000,'installmentAmount':6666.67,'totalInstallments':3}").andExpect(status().isCreated());

        BigDecimal recovered = BigDecimal.ZERO;
        for (int month = 0; month < 5; month++) {
            String period = first.plusMonths(month).toString();
            calculate(period);
            long run = calculate(period);
            recovered = recovered.add(new BigDecimal(net).subtract(line(run, "EMP001").path("netPay").decimalValue()));
            assertEquals(Math.max(0, 3 - month), loan("EMP001").path("remainingInstallments").asInt(), "before lock");
            lock(run);
            assertEquals(Math.max(0, 2 - month), loan("EMP001").path("remainingInstallments").asInt(), "after lock");
        }
        assertEquals(0, new BigDecimal("20000").compareTo(recovered), "recovered " + recovered);
        assertEquals("COMPLETED", loan("EMP001").path("status").asText());
    }

    @Test
    @DisplayName("Loan recovery never pushes net pay below zero")
    void loanRecoveryIsCapped() throws Exception {
        post("hrmanager", "/loans", "{'empId':" + employeeId("EMP004")
                + ",'loanAmount':500000,'installmentAmount':250000,'totalInstallments':2}").andExpect(status().isCreated());
        JsonNode line = line(calculate(YearMonth.now().toString()), "EMP004");
        assertAmount("0", line, "netPay");
        assertAmount("0", line, "shortfall");
    }

    @Test
    @DisplayName("Fixed deductions above earnings are reported as a shortfall")
    void shortfallIsReported() throws Exception {
        String before = line(calculate("2026-11"), "EMP004").path("netPay").asText();
        addComponent("EMP004", "SALARY_ADVANCE", "200000", "2026-11-01", null);
        JsonNode line = line(calculate("2026-11"), "EMP004");
        assertAmount("0", line, "netPay");
        assertAmount(new BigDecimal("200000").subtract(new BigDecimal(before)).toPlainString(), line, "shortfall");
    }

    @Test
    @DisplayName("A loan is not deducted in periods before it was issued")
    void loanStartsWhenIssued() throws Exception {
        String before = line(calculate("2026-10"), "EMP001").path("netPay").asText();
        post("hrmanager", "/loans", "{'empId':" + employeeId("EMP001")
                + ",'loanAmount':1000,'installmentAmount':1000,'totalInstallments':1}").andExpect(status().isCreated());
        assertAmount(before, line(calculate("2026-10"), "EMP001"), "netPay");
    }

    @Test
    @DisplayName("Installments must add up to the loan")
    void loanTermsAreValidated() throws Exception {
        String body = "{'empId':" + employeeId("EMP001") + ",'loanAmount':%s,'installmentAmount':%s,'totalInstallments':%s}";
        post("hrmanager", "/loans", body.formatted(100, 99999, -5)).andExpect(status().isBadRequest());
        post("hrmanager", "/loans", body.formatted(12000, 500, 12)).andExpect(status().isBadRequest());
        post("hrmanager", "/loans", body.formatted(12000, 6000, 12)).andExpect(status().isBadRequest());
        post("hrmanager", "/loans", body.formatted(100000, 33333.33, 3)).andExpect(status().isCreated());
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
