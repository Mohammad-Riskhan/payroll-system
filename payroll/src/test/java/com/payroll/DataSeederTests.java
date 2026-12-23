package com.payroll;

import com.payroll.common.DataSeeder;
import com.payroll.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;

class DataSeederTests extends IntegrationTestBase {

    @Autowired
    private DataSeeder dataSeeder;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void resetInitialPassword() {
        ReflectionTestUtils.setField(dataSeeder, "initialPassword", "");
    }

    private void restart(String initialPassword) {
        ReflectionTestUtils.setField(dataSeeder, "initialPassword", initialPassword);
        dataSeeder.run();
        em.flush();
        em.clear();
    }

    private void setPassword(String password) {
        jdbc.update("UPDATE users SET password_hash = ? WHERE username = 'admin'", passwordEncoder.encode(password));
        em.clear();
    }

    private void assertPassword(String expected) {
        assertTrue(passwordEncoder.matches(expected,
                userRepository.findByUsername("admin").orElseThrow().getPasswordHash()));
    }

    @Test
    @DisplayName("A restart never overwrites a password the administrator chose")
    void restartKeepsChosenPassword() {
        setPassword("My-Own-Secret");
        restart("");
        assertPassword("My-Own-Secret");
        restart("From-Environment");
        assertPassword("My-Own-Secret");
    }

    @Test
    @DisplayName("ADMIN_INITIAL_PASSWORD replaces the public demo password")
    void initialPasswordReplacesDemoPassword() {
        setPassword("Admin@123");
        restart("From-Environment");
        assertPassword("From-Environment");
    }
}
