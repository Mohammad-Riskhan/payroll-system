package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import com.payroll.security.CustomUserDetailsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Requests that arrive at the same moment. They need committed data, so nothing is rolled back here:
 * everything happens in the year 2031 and is removed afterwards.
 */
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ConcurrentRequestTests extends IntegrationTestBase {

    private static final int REQUESTS = 6;

    @Autowired
    private CustomUserDetailsService users;

    private MockHttpServletResponse send(String username, HttpMethod method, String path, String body) throws Exception {
        var request = MockMvcRequestBuilders.request(method, "/api/v1" + path).with(user(users.loadUserByUsername(username)));
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"'));
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private List<Integer> sendTogether(String username, HttpMethod method, String path, String body) throws Exception {
        return runTogether(Collections.nCopies(REQUESTS, () -> send(username, method, path, body).getStatus()));
    }

    private List<Integer> runTogether(List<Callable<Integer>> requests) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(requests.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> pending = new ArrayList<>();
            for (Callable<Integer> request : requests) {
                pending.add(pool.submit(() -> {
                    start.await();
                    return request.call();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> status : pending) {
                statuses.add(status.get());
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString()).path("data");
    }

    @AfterEach
    void removeTestData() {
        jdbc.update("DELETE FROM leave_requests WHERE start_date >= '2031-01-01'");
        jdbc.update("DELETE FROM leave_balances WHERE year = 2031");
        jdbc.update("DELETE FROM loan_installments WHERE pay_period LIKE '2031-%'");
        jdbc.update("DELETE i FROM payslip_items i JOIN payslips p ON p.id = i.payslip_id WHERE p.pay_period LIKE '2031-%'");
        jdbc.update("DELETE FROM payslips WHERE pay_period LIKE '2031-%'");
        jdbc.update("DELETE l FROM payroll_run_lines l JOIN payroll_runs r ON r.id = l.payroll_run_id "
                + "JOIN payroll_periods p ON p.id = r.payroll_period_id WHERE p.period_code LIKE '2031-%'");
        jdbc.update("DELETE r FROM payroll_runs r JOIN payroll_periods p ON p.id = r.payroll_period_id "
                + "WHERE p.period_code LIKE '2031-%'");
        jdbc.update("DELETE FROM payroll_periods WHERE period_code LIKE '2031-%'");
    }

    @Test
    @DisplayName("Opening the leave page several times at once does not break leave")
    void balancesAreNotDuplicated() throws Exception {
        String path = "/leaves/balances/employee/" + employeeId("EMP002") + "?year=2031";
        assertEquals(Collections.nCopies(REQUESTS, 200), sendTogether("hrmanager", HttpMethod.GET, path, null));
        assertEquals(4, body(send("hrmanager", HttpMethod.GET, path, null)).size());
    }

    @Test
    @DisplayName("Approving the same request several times at once uses the days once")
    void leaveIsUsedOnce() throws Exception {
        long emp = employeeId("EMP002");
        long id = body(send("hrmanager", HttpMethod.POST, "/leaves/apply", "{'empId':" + emp
                + ",'leaveTypeId':1,'startDate':'2031-03-03','endDate':'2031-03-04'}")).path("id").asLong();

        List<Integer> statuses = sendTogether("hrmanager", HttpMethod.PATCH, "/leaves/requests/" + id + "/status?status=APPROVED", null);

        assertEquals(1, Collections.frequency(statuses, 200), statuses.toString());
        assertEquals(REQUESTS - 1, Collections.frequency(statuses, 400), statuses.toString());
        assertEquals(2, jdbc.queryForObject("SELECT SUM(used_days) FROM leave_balances WHERE emp_id = ? AND year = 2031",
                Integer.class, emp));
    }

    @Test
    @DisplayName("Calculating the same payroll several times at once leaves one line per employee")
    void payrollIsCalculatedOnce() throws Exception {
        String request = "{'periodCode':'2031-01'}";
        assertEquals(200, send("payrollofficer", HttpMethod.POST, "/payroll/calculate", request).getStatus());

        List<Integer> statuses = sendTogether("payrollofficer", HttpMethod.POST, "/payroll/calculate", request);

        assertTrue(statuses.stream().allMatch(s -> s == 200 || s == 409), statuses.toString());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM (SELECT 1 FROM payslips WHERE pay_period = '2031-01' "
                + "GROUP BY emp_id HAVING COUNT(*) > 1) duplicates", Integer.class));
    }

    @Test
    @DisplayName("Locking a payroll while it is being recalculated does not deadlock")
    void lockAndCalculateDoNotDeadlock() throws Exception {
        for (int month = 1; month <= 5; month++) {
            String request = "{'periodCode':'2031-0" + month + "'}";
            long run = body(send("payrollofficer", HttpMethod.POST, "/payroll/calculate", request)).path("id").asLong();
            Callable<Integer> calculate = () -> send("payrollofficer", HttpMethod.POST, "/payroll/calculate", request).getStatus();
            Callable<Integer> lock = () -> send("payrollofficer", HttpMethod.POST, "/payroll/" + run + "/lock", null).getStatus();

            List<Integer> statuses = runTogether(List.of(calculate, lock, calculate, calculate));

            assertEquals(200, statuses.get(1), statuses.toString());
            // A calculation that comes after the lock is refused
            assertTrue(statuses.stream().allMatch(s -> s == 200 || s == 400), statuses.toString());
            assertEquals("LOCKED", body(send("payrollofficer", HttpMethod.GET, "/payroll/runs/" + run, null)).path("status").asText());
        }
    }
}
