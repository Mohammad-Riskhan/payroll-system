package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LeaveTests extends IntegrationTestBase {

    /** Casual leave: 7 days a year. */
    private ResultActions apply(String from, String to) throws Exception {
        Long type = jdbc.queryForObject("SELECT id FROM leave_types WHERE name = 'Casual Leave'", Long.class);
        return post("hrmanager", "/leaves/apply", "{'empId':" + employeeId("EMP001") + ",'leaveTypeId':" + type
                + ",'startDate':'" + from + "','endDate':'" + to + "'}");
    }

    private long applied(String from, String to) throws Exception {
        return data(apply(from, to).andExpect(status().isCreated())).path("id").asLong();
    }

    private void setStatus(long id, String newStatus, HttpStatus expected) throws Exception {
        call("hrmanager", HttpMethod.PATCH, "/leaves/requests/" + id + "/status?status=" + newStatus, null)
                .andExpect(status().is(expected.value()));
    }

    private void assertUsed(String days) throws Exception {
        for (JsonNode balance : data(get("hrmanager", "/leaves/balances/employee/" + employeeId("EMP001") + "?year=2026"))) {
            if ("Casual Leave".equals(balance.path("leaveTypeName").asText())) {
                assertAmount(days, balance, "usedDays");
            }
        }
    }

    @Test
    @DisplayName("Approval uses balance even if nobody opened it before; cancelling gives it back once")
    void approvalAndCancellation() throws Exception {
        long id = applied("2026-03-02", "2026-03-04");
        setStatus(id, "APPROVED", HttpStatus.OK);
        assertUsed("3");
        setStatus(id, "APPROVED", HttpStatus.BAD_REQUEST);
        assertUsed("3");
        setStatus(id, "REJECTED", HttpStatus.OK);
        assertUsed("0");
        setStatus(id, "REJECTED", HttpStatus.BAD_REQUEST);
        setStatus(id, "APPROVED", HttpStatus.BAD_REQUEST);
        assertUsed("0");
    }

    @Test
    @DisplayName("Leave above the yearly allowance is refused when applying and when approving")
    void allowanceIsEnforced() throws Exception {
        apply("2026-03-02", "2026-03-09").andExpect(status().isBadRequest()); // 8 days
        long first = applied("2026-03-02", "2026-03-06");
        long second = applied("2026-04-06", "2026-04-08");
        setStatus(first, "APPROVED", HttpStatus.OK);
        setStatus(second, "APPROVED", HttpStatus.BAD_REQUEST); // 5 + 3 > 7
        assertUsed("5");
    }

    @Test
    @DisplayName("Overlapping requests, requests across years and unknown statuses are refused")
    void invalidRequests() throws Exception {
        long id = applied("2026-03-02", "2026-03-04");
        apply("2026-03-04", "2026-03-05").andExpect(status().isBadRequest());
        apply("2026-12-30", "2027-01-02").andExpect(status().isBadRequest());
        setStatus(id, "BANANA", HttpStatus.BAD_REQUEST);
        setStatus(id, "REJECTED", HttpStatus.OK);
        apply("2026-03-04", "2026-03-05").andExpect(status().isCreated()); // rejected leave no longer blocks
    }
}
