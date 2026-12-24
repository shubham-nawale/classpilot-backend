package com.classpilot.shared.identity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:identity-schema;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.flyway.enabled=false",
        "classpilot.security.admin-password=test-admin-password"
})
class IdentityAuthorizationSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void hibernateCreatesAuthorizationTablesWithoutFlyway() {
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT LOWER(table_name) FROM information_schema.tables",
                String.class);

        assertTrue(tables.contains("organization_memberships"), tables.toString());
        assertTrue(tables.contains("institution_memberships"), tables.toString());
        assertTrue(tables.contains("platform_roles"), tables.toString());
        assertTrue(tables.contains("user_platform_roles"), tables.toString());
        assertTrue(tables.contains("school_classes"), tables.toString());
        assertTrue(tables.contains("class_teacher_assignments"), tables.toString());
        assertTrue(tables.contains("class_student_memberships"), tables.toString());
        assertTrue(tables.contains("role_requests"), tables.toString());
        assertTrue(tables.contains("role_request_messages"), tables.toString());
    }
}
