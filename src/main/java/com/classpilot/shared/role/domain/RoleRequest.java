package com.classpilot.shared.role.domain;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.shared.identity.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "role_requests", uniqueConstraints = @UniqueConstraint(
        name = "uk_role_requests_open_key",
        columnNames = "open_key"), indexes = {
        @Index(name = "idx_role_requests_requester_created", columnList = "requester_user_id,created_at"),
        @Index(name = "idx_role_requests_org_status", columnList = "organization_id,status"),
        @Index(name = "idx_role_requests_class_status", columnList = "class_id,status")
})
public class RoleRequest {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_user_id", nullable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "institution_id")
    private Institution institution;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private SchoolSection section;

    @Column(name = "student_date_of_birth")
    private LocalDate studentDateOfBirth;

    @Column(name = "student_gender", length = 30)
    private String studentGender;

    @Column(name = "guardian_name", length = 150)
    private String guardianName;

    @Column(name = "guardian_relationship", length = 40)
    private String guardianRelationship;

    @Column(name = "guardian_phone", length = 30)
    private String guardianPhone;

    @Column(name = "guardian_email", length = 254)
    private String guardianEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_role", nullable = false, length = 30)
    private RoleRequestRole requestedRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RoleRequestStatus status;

    @Column(name = "open_key", length = 255)
    private String openKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_reviewer_user_id")
    private User lastReviewer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected RoleRequest() {
    }

    public RoleRequest(
            User requester,
            Organization organization,
            Institution institution,
            SchoolClass schoolClass,
            RoleRequestRole requestedRole) {
        this(requester, organization, institution, schoolClass, null, requestedRole, null, null, null, null, null, null);
    }

    public RoleRequest(
            User requester,
            Organization organization,
            Institution institution,
            SchoolClass schoolClass,
            SchoolSection section,
            RoleRequestRole requestedRole,
            LocalDate studentDateOfBirth,
            String studentGender,
            String guardianName,
            String guardianRelationship,
            String guardianPhone,
            String guardianEmail) {
        this.requester = requester;
        this.organization = organization;
        this.institution = institution;
        this.schoolClass = schoolClass;
        this.section = section;
        this.requestedRole = requestedRole;
        this.studentDateOfBirth = studentDateOfBirth;
        this.studentGender = normalize(studentGender);
        this.guardianName = normalize(guardianName);
        this.guardianRelationship = normalize(guardianRelationship);
        this.guardianPhone = normalize(guardianPhone);
        this.guardianEmail = normalize(guardianEmail);
        this.status = RoleRequestStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = RoleRequestStatus.PENDING;
        if (openKey == null && status == RoleRequestStatus.PENDING) openKey = buildOpenKey();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void transitionTo(RoleRequestStatus status, User reviewer) {
        this.status = status;
        this.lastReviewer = reviewer;
        this.openKey = status == RoleRequestStatus.PENDING || status == RoleRequestStatus.NEEDS_INFORMATION
                ? buildOpenKey()
                : null;
        this.resolvedAt = status == RoleRequestStatus.APPROVED || status == RoleRequestStatus.DECLINED
                ? Instant.now()
                : null;
    }

    public void updateDetails(
            Organization organization,
            Institution institution,
            SchoolClass schoolClass,
            RoleRequestRole requestedRole) {
        updateDetails(organization, institution, schoolClass, null, requestedRole,
                studentDateOfBirth, studentGender, guardianName, guardianRelationship, guardianPhone, guardianEmail);
    }

    public void updateDetails(
            Organization organization,
            Institution institution,
            SchoolClass schoolClass,
            SchoolSection section,
            RoleRequestRole requestedRole,
            LocalDate studentDateOfBirth,
            String studentGender,
            String guardianName,
            String guardianRelationship,
            String guardianPhone,
            String guardianEmail) {
        this.organization = organization;
        this.institution = institution;
        this.schoolClass = schoolClass;
        this.section = section;
        this.requestedRole = requestedRole;
        this.studentDateOfBirth = studentDateOfBirth;
        this.studentGender = normalize(studentGender);
        this.guardianName = normalize(guardianName);
        this.guardianRelationship = normalize(guardianRelationship);
        this.guardianPhone = normalize(guardianPhone);
        this.guardianEmail = normalize(guardianEmail);
        this.openKey = buildOpenKey();
        if (status == RoleRequestStatus.NEEDS_INFORMATION) {
            transitionTo(RoleRequestStatus.PENDING, null);
        }
    }

    private String buildOpenKey() {
        return requester.getId() + ":" + organization.getId() + ":"
                + (institution == null ? "-" : institution.getId()) + ":"
                + (schoolClass == null ? "-" : schoolClass.getId()) + ":"
                + (section == null ? "-" : section.getId()) + ":" + requestedRole.name();
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public String getId() { return id; }
    public User getRequester() { return requester; }
    public Organization getOrganization() { return organization; }
    public Institution getInstitution() { return institution; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public SchoolSection getSection() { return section; }
    public LocalDate getStudentDateOfBirth() { return studentDateOfBirth; }
    public String getStudentGender() { return studentGender; }
    public String getGuardianName() { return guardianName; }
    public String getGuardianRelationship() { return guardianRelationship; }
    public String getGuardianPhone() { return guardianPhone; }
    public String getGuardianEmail() { return guardianEmail; }
    public RoleRequestRole getRequestedRole() { return requestedRole; }
    public RoleRequestStatus getStatus() { return status; }
    public User getLastReviewer() { return lastReviewer; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Long getVersion() { return version; }
}
