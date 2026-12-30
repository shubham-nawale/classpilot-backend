package com.classpilot.shared.learning.domain;

import com.classpilot.organization.domain.model.SchoolClass;
import com.classpilot.organization.domain.model.SchoolSection;
import com.classpilot.shared.identity.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "class_assessments", indexes = @Index(
        name = "idx_class_assessments_class_date", columnList = "class_id,assessment_date"))
public class ClassAssessment {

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
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private User createdBy;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 500)
    private String description;

    @Column(name = "assessment_date", nullable = false)
    private LocalDate assessmentDate;

    @Column(name = "maximum_score", nullable = false, precision = 8, scale = 2)
    private BigDecimal maximumScore;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ClassAssessment() {
    }

    public ClassAssessment(
            SchoolClass schoolClass,
            SchoolSection section,
            User createdBy,
            String title,
            String description,
            LocalDate assessmentDate,
            BigDecimal maximumScore) {
        this.schoolClass = schoolClass;
        this.section = section;
        this.createdBy = createdBy;
        this.title = title.trim();
        this.description = normalize(description);
        this.assessmentDate = assessmentDate;
        this.maximumScore = maximumScore;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public String getId() { return id; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public SchoolSection getSection() { return section; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public LocalDate getAssessmentDate() { return assessmentDate; }
    public BigDecimal getMaximumScore() { return maximumScore; }
}
