package com.qilin.product;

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
class ProductCatalogMigrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("shop_product")
            .withUsername("test")
            .withPassword("test");

    @Test
    void flywayCreatesAndSeedsCatalog() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             ResultSet products = connection.createStatement()
                     .executeQuery("SELECT COUNT(*) FROM product");
             ResultSet categories = connection.createStatement()
                     .executeQuery("SELECT COUNT(*) FROM product_category");
             ResultSet stockMismatches = connection.createStatement()
                     .executeQuery("""
                             SELECT COUNT(*) FROM product p
                             LEFT JOIN (
                               SELECT product_id, SUM(stock) AS total_stock
                               FROM product_sku GROUP BY product_id
                             ) s ON s.product_id = p.id
                             WHERE p.stock <> COALESCE(s.total_stock, 0)
                             """)) {
            assertTrue(products.next());
            assertEquals(40, products.getInt(1));
            assertTrue(categories.next());
            assertEquals(32, categories.getInt(1));
            assertTrue(stockMismatches.next());
            assertEquals(0, stockMismatches.getInt(1));
        }
    }
}
