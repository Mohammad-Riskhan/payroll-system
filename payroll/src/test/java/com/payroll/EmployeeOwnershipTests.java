package com.payroll;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.List;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmployeeOwnershipTests extends IntegrationTestBase {

    private List<String> personalPages(long empId) {
        return List.of(
                "/employees/" + empId,
                "/attendance/employee/" + empId + "/period/2026-10",
                "/attendance/overtime/employee/" + empId + "/period/2026-10",
                "/leaves/balances/employee/" + empId,
                "/leaves/requests/employee/" + empId,
                "/loans/employee/" + empId);
    }

    @Test
    @DisplayName("An employee cannot read another employee's records")
    void cannotReadOthers() throws Exception {
        long other = employeeId("EMP001");
        for (String page : personalPages(other)) {
            get("employee", page).andExpect(status().isForbidden());
        }
        get("employee", "/reports/payslips/employee/" + other + "/period/2026-10").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An employee can read their own records")
    void canReadOwn() throws Exception {
        long own = employeeId("EMP004");
        for (String page : personalPages(own)) {
            get("employee", page).andExpect(status().isOk());
        }
        get("employee", "/auth/me").andExpect(jsonPath("$.data.employeeId").value(own));
    }

    @Test
    @DisplayName("An employee can apply for leave only for themselves")
    void leaveOnlyForSelf() throws Exception {
        String body = "{'empId':%d,'leaveTypeId':1,'startDate':'2026-11-02','endDate':'2026-11-03'}";
        call("employee", HttpMethod.POST, "/leaves/apply", body.formatted(employeeId("EMP001")))
                .andExpect(status().isForbidden());
        call("employee", HttpMethod.POST, "/leaves/apply", body.formatted(employeeId("EMP004")))
                .andExpect(status().isCreated());
        call("hrmanager", HttpMethod.POST, "/leaves/apply", body.formatted(employeeId("EMP001")))
                .andExpect(status().isCreated());
    }
}
