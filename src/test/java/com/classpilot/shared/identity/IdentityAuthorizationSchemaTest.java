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
        assertTrue(tables.contains("school_sections"), tables.toString());
        assertTrue(tables.contains("student_profiles"), tables.toString());
        assertTrue(tables.contains("student_guardians"), tables.toString());
        assertTrue(tables.contains("student_addresses"), tables.toString());
        assertTrue(tables.contains("class_attendance"), tables.toString());
        assertTrue(tables.contains("class_assessments"), tables.toString());
        assertTrue(tables.contains("assessment_results"), tables.toString());
        assertTrue(tables.contains("student_achievements"), tables.toString());

        List<String> userColumns = jdbcTemplate.queryForList(
                "SELECT LOWER(column_name) FROM information_schema.columns "
                        + "WHERE LOWER(table_name) = 'users'",
                String.class);
        List<String> placementColumns = jdbcTemplate.queryForList(
                "SELECT LOWER(column_name) FROM information_schema.columns "
                        + "WHERE LOWER(table_name) = 'class_student_memberships'",
                String.class);
        List<String> requestColumns = jdbcTemplate.queryForList(
                "SELECT LOWER(column_name) FROM information_schema.columns "
                        + "WHERE LOWER(table_name) = 'role_requests'",
                String.class);
        List<String> teacherAssignmentColumns = jdbcTemplate.queryForList(
                "SELECT LOWER(column_name) FROM information_schema.columns "
                        + "WHERE LOWER(table_name) = 'class_teacher_assignments'",
                String.class);
        assertTrue(userColumns.contains("must_change_password"), userColumns.toString());
        assertTrue(placementColumns.contains("section_id"), placementColumns.toString());
        assertTrue(requestColumns.contains("guardian_phone"), requestColumns.toString());
        assertTrue(teacherAssignmentColumns.contains("is_class_teacher"), teacherAssignmentColumns.toString());
        assertTrue(teacherAssignmentColumns.contains("class_teacher_institution_id"),
                teacherAssignmentColumns.toString());
        assertTrue(teacherAssignmentColumns.contains("section_id"), teacherAssignmentColumns.toString());
        assertTrue(teacherAssignmentColumns.contains("teaching_subject"), teacherAssignmentColumns.toString());
    }
}
