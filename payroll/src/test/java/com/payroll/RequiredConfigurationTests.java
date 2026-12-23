package com.payroll;

import com.payroll.common.InvalidConfigurationException;
import com.payroll.common.RequiredConfigurationCheck;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class RequiredConfigurationTests {

    private static final String VALID_SECRET = "0123456789abcdef0123456789abcdef";

    /** Same placeholders as application.properties, without the variables behind them. */
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("jwt.secret", "${JWT_SECRET}")
            .withProperty("spring.datasource.password", "${DB_PASSWORD}");

    private void check() {
        RequiredConfigurationCheck check = new RequiredConfigurationCheck();
        check.setEnvironment(environment);
        check.postProcessBeanFactory(null);
    }

    @Test
    @DisplayName("All missing settings are reported together")
    void reportsEverythingMissing() {
        String message = assertThrows(InvalidConfigurationException.class, this::check).getMessage();
        assertTrue(message.contains("JWT_SECRET is not set"));
        assertTrue(message.contains("DB_PASSWORD is not set"));
    }

    @Test
    @DisplayName("A blank secret counts as missing")
    void rejectsBlankSecret() {
        environment.withProperty("JWT_SECRET", " ").withProperty("DB_PASSWORD", "x");
        String message = assertThrows(InvalidConfigurationException.class, this::check).getMessage();
        assertEquals("JWT_SECRET is not set. Generate one with: openssl rand -hex 32", message);
    }

    @Test
    @DisplayName("A short secret is refused without showing it")
    void rejectsShortSecret() {
        String secret = VALID_SECRET.substring(1);
        environment.withProperty("JWT_SECRET", secret).withProperty("DB_PASSWORD", "x");
        String message = assertThrows(InvalidConfigurationException.class, this::check).getMessage();
        assertTrue(message.contains("too short"));
        assertFalse(message.contains(secret));
    }

    @Test
    @DisplayName("A 32 character secret is accepted, also with an empty database password")
    void acceptsValidSettings() {
        environment.withProperty("JWT_SECRET", VALID_SECRET).withProperty("DB_PASSWORD", "");
        assertDoesNotThrow(this::check);
    }
}
