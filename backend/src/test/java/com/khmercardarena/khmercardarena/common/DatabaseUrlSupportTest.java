package com.khmercardarena.khmercardarena.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Properties;

import org.junit.jupiter.api.Test;

class DatabaseUrlSupportTest {

    @Test
    void parsesNeonUrlWithSslAndEncodedPassword() {
        var parsed = DatabaseUrlSupport.parse(
                "postgresql://neondb_owner:abc%40123@ep-cool-forest.aws.neon.tech:5432/neondb?sslmode=require");
        assertNotNull(parsed);
        assertEquals(
                "jdbc:postgresql://ep-cool-forest.aws.neon.tech:5432/neondb?sslmode=require",
                parsed.jdbcUrl());
        assertEquals("neondb_owner", parsed.username());
        assertEquals("abc@123", parsed.password());
    }

    @Test
    void parsesRenderPostgresUrlWithoutExplicitPort() {
        Properties props = new Properties();
        DatabaseUrlSupport.apply("postgres://arena_user:secret@dpg-12345-a/khmer_card_arena", props);
        assertEquals(
                "jdbc:postgresql://dpg-12345-a/khmer_card_arena",
                props.getProperty("spring.datasource.url"));
        assertEquals("arena_user", props.getProperty("spring.datasource.username"));
        assertEquals("secret", props.getProperty("spring.datasource.password"));
    }

    @Test
    void ignoresBlankOrUnsupportedUrls() {
        assertNull(DatabaseUrlSupport.parse("   "));
        assertNull(DatabaseUrlSupport.parse("mysql://user:pass@host/db"));
    }
}
