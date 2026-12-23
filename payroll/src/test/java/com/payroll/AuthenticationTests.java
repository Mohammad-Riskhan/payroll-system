package com.payroll;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthenticationTests extends IntegrationTestBase {

    private String login(String username) throws Exception {
        String body = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).path("data").path("token").asText();
    }

    @Test
    @DisplayName("Requests without a token get 401 JSON, not a server error")
    void missingTokenIsUnauthorized() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/employees"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Requests with an invalid token get 401")
    void invalidTokenIsUnauthorized() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/employees").header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A valid token works until the account is disabled")
    void disabledAccountLosesAccess() throws Exception {
        String token = login("hrmanager");
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        jdbc.update("UPDATE users SET is_active = FALSE WHERE username = 'hrmanager'");
        em.clear();

        mvc.perform(MockMvcRequestBuilders.get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"hrmanager\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isUnauthorized());
    }
}
