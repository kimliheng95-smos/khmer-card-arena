package com.khmercardarena.khmercardarena.common;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Translates cloud-style {@code DATABASE_URL} ({@code postgres://} or {@code postgresql://})
 * strings from Neon, Render, or Railway into Spring JDBC properties before Boot starts.
 */
public final class DatabaseUrlSupport {

    public record ParsedDatabaseUrl(String jdbcUrl, String username, String password) {
    }

    private DatabaseUrlSupport() {
    }

    public static void applyIfPresent() {
        String explicitJdbc = System.getenv("SPRING_DATASOURCE_URL");
        if ((explicitJdbc != null && !explicitJdbc.isBlank())
                || System.getProperty("spring.datasource.url") != null) {
            return;
        }
        String raw = System.getenv("DATABASE_URL");
        if (raw == null || raw.isBlank()) {
            return;
        }
        Properties target = System.getProperties();
        apply(raw, target);
    }

    static void apply(String rawDatabaseUrl, Properties target) {
        ParsedDatabaseUrl parsed = parse(rawDatabaseUrl);
        if (parsed == null) {
            return;
        }
        target.setProperty("spring.datasource.url", parsed.jdbcUrl());
        if (parsed.username() != null) {
            target.setProperty("spring.datasource.username", parsed.username());
        }
        if (parsed.password() != null) {
            target.setProperty("spring.datasource.password", parsed.password());
        }
    }

    public static ParsedDatabaseUrl parse(String rawDatabaseUrl) {
        if (rawDatabaseUrl == null || rawDatabaseUrl.isBlank()) {
            return null;
        }
        String trimmed = rawDatabaseUrl.trim();
        if (trimmed.startsWith("jdbc:")) {
            return new ParsedDatabaseUrl(trimmed, null, null);
        }
        if (!trimmed.startsWith("postgres://") && !trimmed.startsWith("postgresql://")) {
            return null;
        }

        URI uri = URI.create(trimmed);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return null;
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
        if (uri.getPort() > 0) {
            jdbc.append(':').append(uri.getPort());
        }
        String path = uri.getRawPath();
        if (path != null && !path.isBlank()) {
            jdbc.append(path);
        }
        String query = uri.getRawQuery();
        if (query != null && !query.isBlank()) {
            jdbc.append('?').append(query);
        }

        String username = null;
        String password = null;
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null && !userInfo.isEmpty()) {
            int colon = userInfo.indexOf(':');
            if (colon >= 0) {
                username = decode(userInfo.substring(0, colon));
                password = decode(userInfo.substring(colon + 1));
            } else {
                username = decode(userInfo);
            }
        }

        return new ParsedDatabaseUrl(jdbc.toString(), username, password);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
