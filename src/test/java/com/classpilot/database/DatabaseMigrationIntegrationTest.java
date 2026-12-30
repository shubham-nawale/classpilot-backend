package com.classpilot.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.classpilot.organization.domain.enums.InstitutionType;
import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.shared.identity.domain.model.User;
import com.classpilot.shared.identity.domain.model.UserCredential;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserCredentialRepository;
import com.classpilot.shared.identity.infrastructure.persistence.repository.UserRepository;
import com.classpilot.support.MySqlIntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "classpilot.security.admin-username=test-admin",
        "classpilot.security.admin-password=test-pass"
})
@Transactional
class DatabaseMigrationIntegrationTest extends MySqlIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private InstitutionRepository institutionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserCredentialRepository userCredentialRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void flywayMigratesEmptyMySqlDatabaseInVersionOrder() {
        List<String> versions = Arrays.stream(flyway.info().applied())
                .map(MigrationInfo::getVersion)
                .map(Object::toString)
                .toList();

        assertEquals(
                List.of("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15"),
                versions);
        assertEquals("15", flyway.info().current().getVersion().getVersion());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = 'firebase_identities'",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platform_roles WHERE code = 'PLATFORM_ADMIN'",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'institutions' "
                        + "AND index_name = 'idx_institutions_org_id'",
                Integer.class));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name IN ('organizations', 'institutions') "
                        + "AND column_name IN ('created_at', 'updated_at') "
                        + "AND datetime_precision = 6",
                Integer.class));
        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() "
                        + "AND table_name IN ('school_sections', 'student_profiles', "
                        + "'student_guardians', 'student_addresses')",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'users' "
                        + "AND column_name = 'must_change_password'",
                Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'role_requests' "
                        + "AND column_name = 'section_id'",
                Integer.class));
    }

    @Test
    void organizationAndInstitutionPersistWithUuidIdentifiersAndRelationship() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("North Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "North Campus", uniqueCode("INST"), InstitutionType.COACHING));
        String organizationId = organization.getId();
        String institutionId = institution.getId();

        assertNotNull(UUID.fromString(organizationId));
        assertNotNull(UUID.fromString(institutionId));
        assertEquals(organizationId, jdbcTemplate.queryForObject(
                "SELECT id FROM organizations WHERE id = ?",
                String.class,
                organizationId));

        entityManager.clear();
        Institution persisted = institutionRepository.findById(institutionId).orElseThrow();
        assertEquals(organizationId, persisted.getOrganization().getId());
        assertEquals(institutionId, persisted.getId());
    }

    @Test
    void credentialsPersistThroughSharedUserPrimaryKey() {
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), "user@example.test", "Test User"));
        UserCredential credential = userCredentialRepository.saveAndFlush(
                new UserCredential(user, new BCryptPasswordEncoder().encode("integration-test-password")));

        entityManager.clear();
        UserCredential persisted = userCredentialRepository.findById(user.getId()).orElseThrow();

        assertEquals(user.getId(), credential.getUserId());
        assertEquals(user.getId(), persisted.getUserId());
        assertEquals(user.getId(), persisted.getUser().getId());
    }

    @Test
    void hibernateValidatesAllMappedEntitiesAgainstMigratedSchema() {
        assertNotNull(entityManager.getMetamodel().entity(Organization.class));
        assertNotNull(entityManager.getMetamodel().entity(Institution.class));
        assertNotNull(entityManager.getMetamodel().entity(User.class));
        assertNotNull(entityManager.getMetamodel().entity(UserCredential.class));
    }

    @Test
    void duplicateOrganizationCodeIsRejected() {
        String code = uniqueCode("DUPORG");
        organizationRepository.saveAndFlush(new Organization("First", code));

        assertThrows(DataIntegrityViolationException.class,
                () -> organizationRepository.saveAndFlush(new Organization("Second", code)));
    }

    @Test
    void duplicateInstitutionCodeWithinOrganizationIsRejected() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("West Academy", uniqueCode("ORG")));
        String code = uniqueCode("DUPINST");
        institutionRepository.saveAndFlush(
                new Institution(organization, "First Campus", code, InstitutionType.SCHOOL));

        assertThrows(DataIntegrityViolationException.class,
                () -> institutionRepository.saveAndFlush(
                        new Institution(organization, "Second Campus", code, InstitutionType.SCHOOL)));
    }

    @Test
    void duplicateUsernameIsRejected() {
        String username = "user-" + UUID.randomUUID();
        String email = UUID.randomUUID() + "@example.test";
        userRepository.saveAndFlush(new User(username, email, "First User"));

        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(new User(username, UUID.randomUUID() + "@example.test", "Duplicate Username")));
    }

    @Test
    void duplicateEmailIsRejected() {
        String email = UUID.randomUUID() + "@example.test";
        userRepository.saveAndFlush(new User("user-" + UUID.randomUUID(), email, "First User"));

        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(new User("user-" + UUID.randomUUID(), email, "Duplicate Email")));
    }

    @Test
    void requiredColumnsRejectNullValues() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organizations (id, name, code, status, created_at, updated_at, version) "
                        + "VALUES (?, NULL, ?, 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                uniqueCode("NULLNAME")));
    }

    @Test
    void institutionForeignKeyRejectsMissingOrganization() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institutions "
                        + "(id, organization_id, name, code, institution_type, status, created_at, updated_at, version) "
                        + "VALUES (?, ?, 'Orphan Campus', ?, 'SCHOOL', 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                uniqueCode("ORPHAN")));
    }

    @Test
    void userCredentialForeignKeyRejectsMissingUser() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO user_credentials (user_id, password_hash) VALUES (?, ?)",
                UUID.randomUUID().toString(),
                "not-a-real-password-hash"));
    }

    @Test
    void membershipForeignKeysRejectMissingOrganizationsInstitutionsAndUsers() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Foreign Key Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "Foreign Key Campus", uniqueCode("INST"), InstitutionType.SCHOOL));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Foreign Key User"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                user.getId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                organization.getId(),
                UUID.randomUUID().toString()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                user.getId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                institution.getId(),
                UUID.randomUUID().toString()));
    }

    @Test
    void userPlatformRoleForeignKeysRejectMissingUsersAndRoles() {
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Platform Role User"));
        String platformRoleId = jdbcTemplate.queryForObject(
                "SELECT id FROM platform_roles WHERE code = 'PLATFORM_ADMIN'",
                String.class);

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO user_platform_roles (user_id, platform_role_id) VALUES (?, ?)",
                UUID.randomUUID().toString(),
                platformRoleId));
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO user_platform_roles (user_id, platform_role_id) VALUES (?, ?)",
                user.getId(),
                UUID.randomUUID().toString()));
    }

    @Test
    void duplicateOrganizationMembershipIsRejected() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Unique Org Membership Academy", uniqueCode("ORG")));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Unique Membership User"));
        jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                organization.getId(),
                user.getId());

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                organization.getId(),
                user.getId()));
    }

    @Test
    void duplicateInstitutionMembershipIsRejected() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Unique Institution Membership Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "Unique Membership Campus", uniqueCode("INST"), InstitutionType.SCHOOL));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Unique Membership User"));
        jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                institution.getId(),
                user.getId());

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')",
                UUID.randomUUID().toString(),
                institution.getId(),
                user.getId()));
    }

    @Test
    void institutionAdminRoleRequestsAreAcceptedByTheMigratedSchema() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Institution Admin Request Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "Institution Admin Request Campus", uniqueCode("INST"),
                        InstitutionType.SCHOOL));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test",
                        "Institution Admin Request User"));
        String requestId = UUID.randomUUID().toString();

        jdbcTemplate.update(
                "INSERT INTO role_requests "
                        + "(id, requester_user_id, organization_id, institution_id, requested_role, status) "
                        + "VALUES (?, ?, ?, ?, 'INSTITUTION_ADMIN', 'PENDING')",
                requestId,
                user.getId(),
                organization.getId(),
                institution.getId());

        assertEquals("INSTITUTION_ADMIN", jdbcTemplate.queryForObject(
                "SELECT requested_role FROM role_requests WHERE id = ?",
                String.class,
                requestId));
    }

    @Test
    void duplicatePlatformRoleCodeIsRejected() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO platform_roles (id, code, description) VALUES (?, ?, ?)",
                UUID.randomUUID().toString(),
                "PLATFORM_ADMIN",
                "Duplicate platform role"));
    }

    @Test
    void organizationStatusCheckConstraintRejectsUnknownValues() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organizations (id, name, code, status, created_at, updated_at, version) "
                        + "VALUES (?, 'Invalid Status', ?, 'UNKNOWN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                uniqueCode("BADSTATUS")));
    }

    @Test
    void institutionTypeCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Enum Academy", uniqueCode("ORG")));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institutions "
                        + "(id, organization_id, name, code, institution_type, status, created_at, updated_at, version) "
                        + "VALUES (?, ?, 'Invalid Type', ?, 'UNKNOWN', 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                organization.getId(),
                uniqueCode("BADTYPE")));
    }

    @Test
    void institutionStatusCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Invalid Status Academy", uniqueCode("ORG")));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institutions "
                        + "(id, organization_id, name, code, institution_type, status, created_at, updated_at, version) "
                        + "VALUES (?, ?, 'Invalid Status', ?, 'SCHOOL', 'UNKNOWN', "
                        + "CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                organization.getId(),
                uniqueCode("BADSTATUS")));
    }

    @Test
    void userStatusCheckConstraintRejectsUnknownValues() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO users "
                        + "(id, username, email, display_name, status, created_at, updated_at, version) "
                        + "VALUES (?, ?, ?, 'Invalid Status', 'UNKNOWN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                UUID.randomUUID().toString(),
                "user-" + UUID.randomUUID(),
                UUID.randomUUID() + "@example.test"));
    }

    @Test
    void organizationMembershipRoleCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Membership Academy", uniqueCode("ORG")));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Membership User"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'UNKNOWN', 'ACTIVE')",
                UUID.randomUUID().toString(),
                organization.getId(),
                user.getId()));
    }

    @Test
    void organizationMembershipStatusCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Membership Academy", uniqueCode("ORG")));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Membership User"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO organization_memberships (id, organization_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'MEMBER', 'UNKNOWN')",
                UUID.randomUUID().toString(),
                organization.getId(),
                user.getId()));
    }

    @Test
    void institutionMembershipRoleCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Institution Membership Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "Membership Campus", uniqueCode("INST"), InstitutionType.SCHOOL));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Membership User"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'UNKNOWN', 'ACTIVE')",
                UUID.randomUUID().toString(),
                institution.getId(),
                user.getId()));
    }

    @Test
    void institutionMembershipStatusCheckConstraintRejectsUnknownValues() {
        Organization organization = organizationRepository.saveAndFlush(
                new Organization("Institution Membership Academy", uniqueCode("ORG")));
        Institution institution = institutionRepository.saveAndFlush(
                new Institution(organization, "Membership Campus", uniqueCode("INST"), InstitutionType.SCHOOL));
        User user = userRepository.saveAndFlush(
                new User("user-" + UUID.randomUUID(), UUID.randomUUID() + "@example.test", "Membership User"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO institution_memberships (id, institution_id, user_id, role, status) "
                        + "VALUES (?, ?, ?, 'TEACHER', 'UNKNOWN')",
                UUID.randomUUID().toString(),
                institution.getId(),
                user.getId()));
    }

    private String uniqueCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
