package com.classpilot.student.domain.model;

import com.classpilot.organization.domain.model.Institution;
import com.classpilot.shared.identity.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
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
@Table(name = "student_profiles", uniqueConstraints = {
        @UniqueConstraint(name = "uk_student_profiles_institution_user", columnNames = {"institution_id", "user_id"}),
        @UniqueConstraint(name = "uk_student_profiles_institution_admission", columnNames = {"institution_id", "admission_number"}),
        @UniqueConstraint(name = "uk_student_profiles_institution_grn", columnNames = {"institution_id", "general_register_number"})
})
public class StudentProfile {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "institution_id", nullable = false)
    private Institution institution;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_student_profiles_user"))
    private User student;

    @Column(name = "admission_number", nullable = false, length = 80)
    private String admissionNumber;

    @Column(name = "general_register_number", length = 80)
    private String generalRegisterNumber;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "gender", length = 30)
    private String gender;

    @Column(name = "caste_category", length = 80)
    private String casteCategory;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected StudentProfile() {
    }

    public StudentProfile(
            Institution institution,
            User student,
            String admissionNumber,
            String generalRegisterNumber,
            LocalDate dateOfBirth,
            String gender,
            String casteCategory) {
        this.institution = institution;
        this.student = student;
        this.admissionNumber = admissionNumber;
        this.generalRegisterNumber = generalRegisterNumber;
        updateDetails(dateOfBirth, gender, casteCategory, generalRegisterNumber);
    }

    public void updateDetails(
            LocalDate dateOfBirth,
            String gender,
            String casteCategory,
            String generalRegisterNumber) {
        this.dateOfBirth = dateOfBirth;
        this.gender = normalize(gender);
        this.casteCategory = normalize(casteCategory);
        this.generalRegisterNumber = normalize(generalRegisterNumber);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public Institution getInstitution() { return institution; }
    public User getStudent() { return student; }
    public String getAdmissionNumber() { return admissionNumber; }
    public String getGeneralRegisterNumber() { return generalRegisterNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getGender() { return gender; }
    public String getCasteCategory() { return casteCategory; }
    public Long getVersion() { return version; }
}
