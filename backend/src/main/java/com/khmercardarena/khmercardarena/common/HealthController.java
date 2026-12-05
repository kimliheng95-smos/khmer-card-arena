
package com.khmercardarena.khmercardarena.common;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;

    public HealthController(ObjectProvider<JdbcTemplate> jdbcTemplateProvider) {
        this.jdbcTemplateProvider = jdbcTemplateProvider;
    }

    @GetMapping("/api/health")
    public String health(@RequestParam(name = "db", defaultValue = "false") boolean warmDatabase) {
        if (warmDatabase) {
            JdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
            if (jdbcTemplate != null) {
                try {
                    jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                } catch (Exception ignored) {
                    // Best-effort DB wake-up; container health still reports 200 for probes.
                }
            }
        }
        return "Khmer Card Arena API is running!";
    }
}
