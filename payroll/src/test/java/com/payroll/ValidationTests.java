package com.payroll;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Year;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ValidationTests extends IntegrationTestBase {

    private ResultActions saveEmployee(HttpMethod method, String path, String nic, String bank) throws Exception {
        return call("hrmanager", method, path, "{'empNo':'EMP900','firstName':'Test','lastName':'Person','nic':'" + nic
                + "','joinedDate':'2026-01-01','departmentId':1,'designationId':1,'basicSalary':1000" + bank + "}");
    }

    @ParameterizedTest(name = "worked {0} + no-pay {1} -> {2}")
    @CsvSource({"20, 2, 201", "31, 0, 201", "31, 1, 400", "20, -1, 400", "-1, 0, 400"})
    @DisplayName("Attendance days must fit in a month")
    void attendanceDays(String worked, String noPay, int expected) throws Exception {
        int actual = post("hrmanager", "/attendance", "{'empId':" + employeeId("EMP001")
                + ",'payPeriod':'2026-11','workedDays':" + worked + ",'noPayDays':" + noPay + "}")
                .andReturn().getResponse().getStatus();
        assertEquals(expected / 100, actual / 100, "status " + actual);
    }

    @ParameterizedTest(name = "NIC {0} -> {1}")
    @CsvSource({"901234567V, 201", "901234567x, 201", "200012345678, 201", "12345, 400", "90123456789V, 400", "199012345678, 400"})
    @DisplayName("NIC must have the old or the new format and be unique")
    void nicFormat(String nic, int expected) throws Exception {
        saveEmployee(HttpMethod.POST, "/employees", nic, "").andExpect(status().is(expected));
    }

    @Test
    @DisplayName("A corrected NIC is saved, but not one that belongs to somebody else")
    void nicCanBeCorrected() throws Exception {
        String path = "/employees/" + employeeId("EMP001");
        saveEmployee(HttpMethod.PUT, path, "199012345679", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nic").value("199012345679"));
        saveEmployee(HttpMethod.PUT, path, "199223456789", "").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Bank details are complete or absent")
    void bankDetails() throws Exception {
        saveEmployee(HttpMethod.POST, "/employees", "200012345678", ",'bankName':'BOC'").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("account number")));
        saveEmployee(HttpMethod.POST, "/employees", "200012345678", ",'bankName':'BOC','branchName':'Main','accountNo':'42'")
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Rates cannot be negative and dates cannot run backwards")
    void ratesAndDates() throws Exception {
        String rule = "{'ruleType':'X','rateOrSlabValue':%s,'effectiveFrom':'2026-05-01','effectiveTo':'%s'}";
        post("admin", "/statutory-rules", rule.formatted("-1", "2026-06-01")).andExpect(status().isBadRequest());
        post("admin", "/statutory-rules", rule.formatted("1", "2026-04-01")).andExpect(status().isBadRequest());
        Long component = jdbc.queryForObject("SELECT id FROM pay_components WHERE code = 'TAX_ADJUSTMENT'", Long.class);
        post("hrmanager", "/employees/" + employeeId("EMP001") + "/salary-components", "{'componentId':" + component
                + ",'amount':1,'effectiveFrom':'2026-05-01','effectiveTo':'2026-04-01'}").andExpect(status().isBadRequest());
        post("payrollofficer", "/payroll/calculate", "{'periodCode':'October'}").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Client mistakes get a 4xx answer, not a server error")
    void clientErrors() throws Exception {
        post("payrollofficer", "/payroll/calculate", "{broken").andExpect(status().isBadRequest());
        get("admin", "/employees/abc").andExpect(status().isBadRequest());
        call("hrmanager", HttpMethod.PATCH, "/leaves/requests/1/status", null).andExpect(status().isBadRequest());
        get("admin", "/no-such-page").andExpect(status().isNotFound());
        call("admin", HttpMethod.DELETE, "/loans", null).andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("Leave balances default to the current year")
    void leaveYear() throws Exception {
        get("hrmanager", "/leaves/balances/employee/" + employeeId("EMP001"))
                .andExpect(jsonPath("$.data[0].year").value(Year.now().getValue()));
    }
}
