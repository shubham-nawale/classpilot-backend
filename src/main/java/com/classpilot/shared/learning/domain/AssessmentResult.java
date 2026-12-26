package com.classpilot.shared.learning.domain;

import com.classpilot.shared.identity.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "assessment_results", uniqueConstraints = @UniqueConstraint(
        name = "uk_assessment_results_assessment_student",
        columnNames = {"assessment_id", "student_user_id"}), indexes = @Index(
                name = "idx_assessment_results_student", columnList = "student_user_id"))
public class AssessmentResult {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_id", nullable = false)
    private ClassAssessment assessment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_user_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "graded_by_user_id", nullable = false)
    private User gradedBy;

    @Column(name = "score", nullable = false, precision = 8, scale = 2)
    private BigDecimal score;

    @Column(length = 500)
    private String feedback;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected AssessmentResult() {
    }

    public AssessmentResult(ClassAssessment assessment, User student, User gradedBy, BigDecimal score, String feedback) {
        this.assessment = assessment;
        this.student = student;
        update(gradedBy, score, feedback);
    }

    public void update(User gradedBy, BigDecimal score, String feedback) {
        this.gradedBy = gradedBy;
        this.score = score;
        this.feedback = feedback == null || feedback.isBlank() ? null : feedback.trim();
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

    public String getId() { return id; }
    public ClassAssessment getAssessment() { return assessment; }
    public User getStudent() { return student; }
    public BigDecimal getScore() { return score; }
    public String getFeedback() { return feedback; }
}
