package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LockedRecordsTests extends IntegrationTestBase {

    @Test
    @DisplayName("Later changes to an employee do not alter a locked payslip")
    void lockedPayslipKeepsItsDetails() throws Exception {
        long id = employeeId("EMP001");
        long run = calculate("2026-10");
        lock(run);
        String payslipPath = "/reports/payslips/employee/" + id + "/period/2026-10";
        JsonNode payslip = data(get("admin", payslipPath));
        JsonNode line = line(run, "EMP001");
        assertAmount(payslip.path("employerEpf").asText(), line, "employerEpf");
        assertAmount(payslip.path("employerEtf").asText(), line, "employerEtf");

        jdbc.update("UPDATE employees SET basic_salary = 1, department_id = "
                + "(SELECT MAX(id) FROM departments), designation_id = (SELECT MAX(id) FROM designations) WHERE id = ?", id);
        jdbc.update("UPDATE employee_bank_details SET account_no = '999' WHERE emp_id = ?", id);

        assertEquals(payslip, data(get("admin", payslipPath)));
        assertEquals(line, line(run, "EMP001"));
    }

    @Test
    @DisplayName("Only a locked run can be paid, once, and only when every account is known")
    void bankTransferRules() throws Exception {
        long run = calculate("2026-10");
        String csvPath = "/reports/bank-transfer-csv/" + run;
        String batchPath = "/payroll/" + run + "/bank-batch";
        get("accountant", csvPath).andExpect(status().isBadRequest());
        post("accountant", batchPath, null).andExpect(status().isBadRequest());

        jdbc.update("DELETE FROM employee_bank_details WHERE emp_id = ?", employeeId("EMP002"));
        calculate("2026-10");
        lock(run);
        get("accountant", csvPath).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("No bank account recorded for: EMP002"));
        post("accountant", batchPath, null).andExpect(status().isBadRequest());

        // Adding the account afterwards is enough
        jdbc.update("INSERT INTO employee_bank_details (emp_id, bank_name, branch_name, account_no) VALUES (?, ?, 'Main', '42')",
                employeeId("EMP002"), "The \"Best\" Bank");
        String csv = get("accountant", csvPath).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("\"42\",\"The \"\"Best\"\" Bank\",\"Main\""), csv);

        JsonNode batch = data(post("accountant", batchPath, null).andExpect(status().isOk()));
        assertAmount(data(get("admin", "/payroll/runs/" + run)).path("totalNet").asText(), batch, "totalAmount");
        post("accountant", batchPath, null).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Attendance and overtime of a locked period cannot be changed")
    void attendanceOfLockedPeriodIsFrozen() throws Exception {
        String attendance = "{'empId':" + employeeId("EMP001") + ",'payPeriod':'%s','workedDays':20,'noPayDays':2}";
        String overtime = "{'empId':" + employeeId("EMP001") + ",'payPeriod':'%s','otHours':10,'otAmount':999999}";
        lock(calculate("2026-10"));

        post("hrmanager", "/attendance", attendance.formatted("2026-10")).andExpect(status().isBadRequest());
        post("hrmanager", "/attendance/overtime", overtime.formatted("2026-10")).andExpect(status().isBadRequest());
        post("hrmanager", "/attendance", attendance.formatted("2026-13")).andExpect(status().isBadRequest());
        post("hrmanager", "/attendance", attendance.formatted("2026-11")).andExpect(status().is2xxSuccessful());

        // 350,000 / 240 * 1.5 * 10; an amount sent by the client is ignored
        JsonNode recorded = data(post("hrmanager", "/attendance/overtime", overtime.formatted("2026-11"))
                .andExpect(status().is2xxSuccessful()));
        assertAmount("21875", recorded, "otAmount");
    }

    @Test
    @DisplayName("The EPF return reports the recorded contributions, not figures derived from fixed rates")
    void epfReturnUsesRecordedContributions() throws Exception {
        jdbc.update("UPDATE statutory_rules SET rate_or_slab_value = 13 WHERE rule_type = 'EPF_EMPLOYER_RATE'");
        jdbc.update("UPDATE statutory_rules SET rate_or_slab_value = 10 WHERE rule_type = 'EPF_EMPLOYEE_RATE'");
        long run = calculate("2026-10");
        JsonNode payslip = data(get("admin", "/reports/payslips/employee/" + employeeId("EMP001") + "/period/2026-10"));

        for (JsonNode record : data(get("admin", "/reports/epf-cform/2026-10")).path("records")) {
            if ("EMP001".equals(record.path("empNo").asText())) {
                assertAmount(payslip.path("employerEpf").asText(), record, "employerEpf12");
                assertAmount(record.path("employeeEpf8").decimalValue().movePointRight(1).toPlainString(),
                        record, "epfLiableEarnings");
                assertAmount(record.path("epfLiableEarnings").asText(), line(run, "EMP001"), "epfLiableEarnings");
                return;
            }
        }
        throw new AssertionError("EMP001 is missing from the return");
    }
}
