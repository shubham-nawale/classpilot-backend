package com.classpilot.shared.identity.domain.model;

import com.classpilot.organization.domain.model.SchoolClass;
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
@Table(name = "class_teacher_assignments", uniqueConstraints = @UniqueConstraint(
        name = "uk_class_teacher_assignments_class_teacher",
        columnNames = {"class_id", "teacher_user_id"}), indexes = @Index(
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
}
