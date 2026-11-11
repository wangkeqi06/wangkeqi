package com.qilin.user.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Fail fast if the account database is reachable but the schema is not usable.
 * Without this check the service can stay "healthy" while every login/reset
 * request fails with a generic 500.
 */
@Slf4j
@Component
public class UserSchemaVerifier implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public UserSchemaVerifier(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer userCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `user`", Integer.class);
        Integer auditTable = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = 'user_login_audit'
                """, Integer.class);
        if (auditTable == null || auditTable != 1) {
            throw new IllegalStateException("user_login_audit table is missing");
        }
        log.info("用户库结构检查通过，当前用户数={}", userCount == null ? 0 : userCount);
    }
}
