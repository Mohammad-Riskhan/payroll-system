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

    @Test
    @DisplayName("APIT uses the bands in force in the payroll period")
    void apitFollowsPeriod() throws Exception {
        assertAmount("44600.00", line(calculate("2026-10"), "EMP001"), "apitTax");
        assertAmount("47100.00", line(calculate("2025-03"), "EMP001"), "apitTax");
    }
}
