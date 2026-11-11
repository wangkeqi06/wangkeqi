package com.qilin.user;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class UserSchemaMigrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("shop_user")
            .withUsername("test")
            .withPassword("test");

    @Test
    void freshMigrationCreatesUsableAccountSchemaAndAdmin() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             ResultSet admin = connection.createStatement().executeQuery("""
                     SELECT COUNT(*) FROM `user`
                     WHERE mail = 'admin@shop.com' AND role = 1
                       AND status = 1 AND delete_time IS NULL
                     """);
             ResultSet tables = connection.createStatement().executeQuery("""
                     SELECT COUNT(*) FROM information_schema.tables
                     WHERE table_schema = 'shop_user'
                       AND table_name IN ('user', 'address', 'user_login_audit')
                     """)) {
            assertTrue(admin.next());
            assertEquals(1, admin.getInt(1));
            assertTrue(tables.next());
            assertEquals(3, tables.getInt(1));
        }
    }
}
