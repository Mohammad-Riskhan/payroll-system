package com.payroll.common;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Stops the startup before any other bean is created, so all missing settings are reported at once
 * and the database is not touched.
 */
@Component
public class RequiredConfigurationCheck implements BeanFactoryPostProcessor, EnvironmentAware {

    /** HMAC-SHA signing needs at least 256 bits. */
    private static final int MIN_SECRET_BYTES = 32;

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problems = new ArrayList<>();

        String secret = read("jwt.secret");
        if (secret == null || secret.isBlank()) {
            problems.add("JWT_SECRET is not set. Generate one with: openssl rand -hex 32");
        } else if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            problems.add("JWT_SECRET is too short: at least " + MIN_SECRET_BYTES
                    + " characters are required. Generate one with: openssl rand -hex 32");
        }

        // An empty password is allowed: a local MySQL may have none
        if (read("spring.datasource.password") == null) {
            problems.add("DB_PASSWORD is not set.");
        }

        if (!problems.isEmpty()) {
            throw new InvalidConfigurationException(problems);
        }
    }

    private String read(String property) {
        try {
            return environment.getProperty(property);
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            return null;
        }
    }
}
