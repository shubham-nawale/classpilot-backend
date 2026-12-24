package com.classpilot.database;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class LegacyIdentifierMigrationIntegrationTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("classpilot_legacy_test")
            .withUsername("classpilot_test")
            .withPassword("classpilot_test");

    @Test
    void v2PreservesExistingNumericIdentifiersAndForeignKeyRelationship() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(),
                MYSQL.getUsername(),
                MYSQL.getPassword());
        Flyway.configure()
                .dataSource(dataSource)
                .target(MigrationVersion.fromVersion("1"))
                .load()
                .migrate();

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update(
                "INSERT INTO organizations (id, name, code, status, created_at, updated_at, version) "
                        + "VALUES (42, 'Legacy Organization', 'LEGACY-ORG', 'ACTIVE', CURRENT_TIMESTAMP, "
                        + "CURRENT_TIMESTAMP, 0)");
        jdbcTemplate.update(
                "INSERT INTO institutions "
                        + "(id, organization_id, name, code, institution_type, status, created_at, updated_at, version) "
                        + "VALUES (84, 42, 'Legacy Institution', 'LEGACY-INST', 'SCHOOL', 'ACTIVE', "
                        + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .load();
        flyway.migrate();

        assertEquals("14", flyway.info().current().getVersion().getVersion());
        assertEquals("42", jdbcTemplate.queryForObject(
                "SELECT id FROM organizations WHERE code = 'LEGACY-ORG'",
                String.class));
        assertEquals("84", jdbcTemplate.queryForObject(
                "SELECT id FROM institutions WHERE code = 'LEGACY-INST'",
                String.class));
        assertEquals("42", jdbcTemplate.queryForObject(
                "SELECT organization_id FROM institutions WHERE code = 'LEGACY-INST'",
                String.class));
    }
}
