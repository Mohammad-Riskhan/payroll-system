package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditTrailTests extends IntegrationTestBase {

    /** Newest entry must name who did what to which record. */
    private void assertLastEntry(String user, String action, String entity, long entityId) throws Exception {
        JsonNode entry = data(get("admin", "/audit-logs?entityName=" + entity)).path(0);
        assertEquals(user + " " + action + " " + entityId, entry.path("username").asText() + " "
                + entry.path("action").asText() + " " + entry.path("entityId").asLong());
    }

    @Test
    @DisplayName("Sensitive actions are written to the audit trail with the acting user")
    void actionsAreAudited() throws Exception {
        long emp = employeeId("EMP001");
        call("admin", HttpMethod.DELETE, "/employees/" + emp + "?leftDate=2027-12-31", null).andExpect(status().isOk());
        assertLastEntry("admin", "DEACTIVATE", "Employee", emp);

        Long transport = jdbc.queryForObject("SELECT id FROM pay_components WHERE code = 'TAX_ADJUSTMENT'", Long.class);
        long component = data(post("hrmanager", "/employees/" + emp + "/salary-components",
                "{'componentId':" + transport + ",'amount':100,'effectiveFrom':'2026-01-01'}")).path("id").asLong();
        assertLastEntry("hrmanager", "CREATE", "SalaryComponent", component);

        long attendance = data(post("hrmanager", "/attendance",
                "{'empId':" + emp + ",'payPeriod':'2026-10','workedDays':20,'noPayDays':2}")).path("id").asLong();
        assertLastEntry("hrmanager", "RECORD", "Attendance", attendance);

        long loan = data(post("hrmanager", "/loans", "{'empId':" + emp
                + ",'loanAmount':100,'installmentAmount':100,'totalInstallments':1}")).path("id").asLong();
        assertLastEntry("hrmanager", "CREATE", "Loan", loan);

        long run = calculate("2026-10");
        assertLastEntry("payrollofficer", "CALCULATE", "PayrollRun", run);
        lock(run);
        assertLastEntry("payrollofficer", "LOCK", "PayrollRun", run);

        long rule = jdbc.queryForObject("SELECT MAX(id) FROM statutory_rules", Long.class);
        call("admin", HttpMethod.DELETE, "/statutory-rules/" + rule, null).andExpect(status().isOk());
        assertLastEntry("admin", "DELETE", "StatutoryRule", rule);
    }

    @Test
    @DisplayName("A refused action leaves no audit entry")
    void refusedActionIsNotAudited() throws Exception {
        long run = calculate("2026-10");
        lock(run);
        post("payrollofficer", "/payroll/" + run + "/lock", null).andExpect(status().isBadRequest());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'LOCK' AND entity_id = ?", Integer.class, run));
    }
}
