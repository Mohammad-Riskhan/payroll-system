package com.payroll.common;

import java.util.List;

/** The application cannot start with the settings it was given. Messages never contain the values. */
public class InvalidConfigurationException extends RuntimeException {

    public InvalidConfigurationException(List<String> problems) {
        super(String.join(System.lineSeparator(), problems));
    }
}
