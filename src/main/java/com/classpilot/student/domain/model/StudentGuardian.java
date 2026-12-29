package com.classpilot.student.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_guardians")
public class StudentGuardian {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile studentProfile;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "relationship", nullable = false, length = 40)
    private String relationship;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", length = 254)
    private String email;

    @Column(name = "is_primary", nullable = false)
    private boolean primaryContact;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected StudentGuardian() {
    }

    public StudentGuardian(
            StudentProfile studentProfile,
            String name,
            String relationship,
            String phone,
            String email,
            boolean primaryContact) {
        this.studentProfile = studentProfile;
        this.name = name.trim();
        this.relationship = relationship.trim();
        this.phone = phone.trim();
        this.email = email == null || email.isBlank() ? null : email.trim().toLowerCase();
        this.primaryContact = primaryContact;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
    }

    public String getId() { return id; }
    public StudentProfile getStudentProfile() { return studentProfile; }
    public String getName() { return name; }
    public String getRelationship() { return relationship; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public boolean isPrimaryContact() { return primaryContact; }
}
