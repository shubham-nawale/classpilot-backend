package com.classpilot.shared.identity.domain.model;

import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "class_student_memberships", uniqueConstraints = @UniqueConstraint(
        name = "uk_class_student_memberships_class_student",
        columnNames = {"class_id", "student_user_id"}), indexes = @Index(
                name = "idx_class_student_memberships_student_status",
                columnList = "student_user_id,status"))
public class ClassStudentMembership {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "section_id")
    private SchoolSection section;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_user_id", nullable = false)
    private User student;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ClassStudentMembership() {
    }

    public ClassStudentMembership(SchoolClass schoolClass, User student) {
        this(schoolClass, null, student);
    }

    public ClassStudentMembership(SchoolClass schoolClass, SchoolSection section, User student) {
        this.id = UUID.randomUUID().toString();
        this.schoolClass = schoolClass;
        this.section = section;
        this.student = student;
        this.status = "ACTIVE";
    }

    public String getStatus() {
        return status;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public SchoolSection getSection() {
        return section;
    }

    public void assignSection(SchoolSection section) {
        if (section != null && !section.getSchoolClass().getId().equals(schoolClass.getId())) {
            throw new IllegalArgumentException("Section must belong to the assigned class");
        }
        this.section = section;
    }

    public void reassign(SchoolClass schoolClass, SchoolSection section) {
        if (section != null && !section.getSchoolClass().getId().equals(schoolClass.getId())) {
            throw new IllegalArgumentException("Section must belong to the assigned class");
        }
        this.schoolClass = schoolClass;
        this.section = section;
    }

    public User getStudent() {
        return student;
    }

    public void activate() {
        status = "ACTIVE";
    }

    public void revoke() {
        status = "INACTIVE";
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = "ACTIVE";
    }
}
