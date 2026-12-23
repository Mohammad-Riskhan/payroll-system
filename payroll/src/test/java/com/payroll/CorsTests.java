package com.payroll;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "CORS_ALLOWED_ORIGINS=https://app.example.com, https://hr.example.com")
class CorsTests extends IntegrationTestBase {

    private ResultActions preflight(String origin) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.options("/api/v1/auth/login")
                .header("Origin", origin)
                .header("Access-Control-Request-Method", "POST"));
    }

    @Test
    @DisplayName("Only the configured frontend addresses are accepted")
    void usesConfiguredOrigins() throws Exception {
        for (String origin : new String[]{"https://app.example.com", "https://hr.example.com"}) {
            preflight(origin).andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        preflight("https://other.example.com").andExpect(status().isForbidden());
    }
}
