package com.classpilot.shared.identity.domain.model;

import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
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
@Table(name = "class_teacher_assignments", uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_class_teacher_assignments_class_teacher",
                columnNames = {"class_id", "teacher_user_id"}),
        @UniqueConstraint(
                name = "uk_class_teacher_assignments_teacher_institution_designation",
                columnNames = {"teacher_user_id", "class_teacher_institution_id"})
}, indexes = @Index(
                name = "idx_class_teacher_assignments_teacher_status",
                columnList = "teacher_user_id,status"))
public class ClassTeacherAssignment {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_user_id", nullable = false)
    private User teacher;

    @Column(name = "is_class_teacher", nullable = false)
    private boolean classTeacher;

    @Column(name = "class_teacher_institution_id", length = 36)
    private String classTeacherInstitutionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "section_id",
            foreignKey = @ForeignKey(name = "fk_class_teacher_assignments_section"))
    private SchoolSection section;

    @Column(name = "teaching_subject", length = 100)
    private String teachingSubject;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ClassTeacherAssignment() {
    }

    public ClassTeacherAssignment(SchoolClass schoolClass, User teacher) {
        this.id = UUID.randomUUID().toString();
        this.schoolClass = schoolClass;
        this.teacher = teacher;
        this.status = "ACTIVE";
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = "ACTIVE";
    }

    public SchoolClass getSchoolClass() { return schoolClass; }
    public User getTeacher() { return teacher; }
    public String getStatus() { return status; }
    public boolean isClassTeacher() { return classTeacher; }
    public SchoolSection getSection() { return section; }
    public String getTeachingSubject() { return teachingSubject; }

    public void activate() {
        status = "ACTIVE";
    }

    public void revoke() {
        status = "INACTIVE";
        clearClassTeacherDesignation();
    }

    public void designateAsClassTeacher(SchoolSection division, String subject) {
        classTeacher = true;
        classTeacherInstitutionId = schoolClass.getInstitution().getId();
        section = division;
        teachingSubject = subject;
    }

    public void clearClassTeacherDesignation() {
        classTeacher = false;
        classTeacherInstitutionId = null;
        section = null;
        teachingSubject = null;
    }
}
