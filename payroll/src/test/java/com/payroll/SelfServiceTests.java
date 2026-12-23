package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SelfServiceTests extends IntegrationTestBase {

    @Test
    @DisplayName("Employees see their own payslips, and only once the payroll is locked")
    void ownPayslipsAfterLock() throws Exception {
        String own = "/reports/payslips/employee/" + employeeId("EMP004");
        long run = calculate("2026-10");
        assertEquals(0, data(get("employee", own).andExpect(status().isOk())).size());
        get("employee", own + "/period/2026-10").andExpect(status().isForbidden());

        lock(run);
        JsonNode payslips = data(get("employee", own));
        assertEquals(1, payslips.size());
        assertEquals("2026-10", payslips.get(0).path("payPeriod").asText());
        assertEquals("EMP004", payslips.get(0).path("empNo").asText());

        get("employee", "/reports/payslips/employee/" + employeeId("EMP001")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("HR can create one employee-only login per employee")
    void createLogin() throws Exception {
        long emp = employeeId("EMP001");
        String path = "/employees/" + emp + "/login";
        String body = "{'username':'%s','email':'%s','password':'%s'}";

        post("payrollofficer", path, body.formatted("kasun", "kasun@example.com", "long-enough")).andExpect(status().isForbidden());
        post("hrmanager", path, body.formatted("kasun", "kasun@example.com", "short")).andExpect(status().isBadRequest());
        post("hrmanager", path, body.formatted("admin", "kasun@example.com", "long-enough")).andExpect(status().isBadRequest());
        post("hrmanager", path, body.formatted("kasun", "kasun@example.com", "long-enough"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.loginUsername").value("kasun"));
        post("hrmanager", path, body.formatted("kasun2", "kasun2@example.com", "long-enough")).andExpect(status().isBadRequest());

        JsonNode login = data(post(null, "/auth/login", "{'username':'kasun','password':'long-enough'}").andExpect(status().isOk()));
        assertEquals("[\"ROLE_EMPLOYEE\"]", login.path("roles").toString());
        assertEquals(emp, login.path("employeeId").asLong());
        get("kasun", "/employees/" + emp).andExpect(status().isOk());
        get("kasun", "/employees").andExpect(status().isForbidden());
    }
}
