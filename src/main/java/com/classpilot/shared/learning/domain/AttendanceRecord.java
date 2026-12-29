package com.classpilot.shared.learning.domain;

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
@Table(name = "class_attendance", uniqueConstraints = @UniqueConstraint(
        name = "uk_class_attendance_class_student_date",
        columnNames = {"class_id", "student_user_id", "attendance_date"}), indexes = {
                @Index(name = "idx_class_attendance_date", columnList = "class_id,attendance_date"),
                @Index(name = "idx_class_attendance_student", columnList = "student_user_id,attendance_date")
        })
public class AttendanceRecord {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "marked_by_user_id", nullable = false)
    private User markedBy;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus status;

    @Column(length = 300)
    private String note;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected AttendanceRecord() {
    }

    public AttendanceRecord(
            SchoolClass schoolClass,
            SchoolSection section,
            User student,
            User markedBy,
            LocalDate attendanceDate,
            AttendanceStatus status,
            String note) {
        this.schoolClass = schoolClass;
        this.section = section;
        this.student = student;
        this.markedBy = markedBy;
        this.attendanceDate = attendanceDate;
        this.status = status;
        this.note = normalize(note);
    }

    public void update(SchoolSection section, User markedBy, AttendanceStatus status, String note) {
        this.section = section;
        this.markedBy = markedBy;
        this.status = status;
        this.note = normalize(note);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (updatedAt == null) updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public String getId() { return id; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public SchoolSection getSection() { return section; }
    public User getStudent() { return student; }
    public LocalDate getAttendanceDate() { return attendanceDate; }
    public AttendanceStatus getStatus() { return status; }
    public String getNote() { return note; }
}
