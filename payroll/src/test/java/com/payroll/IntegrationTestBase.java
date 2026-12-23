package com.payroll;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payroll.security.CustomUserDetailsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Full-stack tests (HTTP -> security -> service -> MySQL). Each test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected EntityManager em;
    @Autowired
    private CustomUserDetailsService userDetailsService;

    protected ResultActions call(String username, HttpMethod method, String path, String body) throws Exception {
        // Start every request from the database, as separate HTTP requests would.
        em.flush();
        em.clear();
        MockHttpServletRequestBuilder builder = request(method, "/api/v1" + path);
        if (username != null) {
            builder.with(user(userDetailsService.loadUserByUsername(username)));
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body.replace('\'', '"'));
        }
        ResultActions result = mvc.perform(builder);
        em.flush();
        return result;
    }

    protected ResultActions get(String username, String path) throws Exception {
        return call(username, HttpMethod.GET, path, null);
    }

    protected ResultActions post(String username, String path, String body) throws Exception {
        return call(username, HttpMethod.POST, path, body);
    }

    protected JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("data");
    }

    protected long employeeId(String empNo) {
        return jdbc.queryForObject("SELECT id FROM employees WHERE emp_no = ?", Long.class, empNo);
    }
}
