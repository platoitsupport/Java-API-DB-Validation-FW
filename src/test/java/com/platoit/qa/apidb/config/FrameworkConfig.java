package com.platoit.qa.apidb.config;

import java.net.URI;

public record FrameworkConfig(
        String apiBaseUrl,
        String jdbcUrl,
        String databaseUsername,
        String databasePassword
) {
    public static FrameworkConfig fromEnvironment() {
        return new FrameworkConfig(
                setting("RBP_API_BASE_URL", "http://127.0.0.1:3000/booking"),
                setting(
                        "RBP_H2_JDBC_URL",
                        "jdbc:h2:tcp://127.0.0.1:9090/mem:rbp-booking;MODE=MySQL"
                ),
                setting("RBP_H2_USERNAME", "user"),
                setting("RBP_H2_PASSWORD", "password")
        );
    }

    public URI apiBaseUri() {
        return URI.create(apiBaseUrl);
    }

    private static String setting(String name, String defaultValue) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            value = System.getenv(name);
        }
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }
}
