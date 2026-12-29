package com.classpilot.shared.learning.domain;

import com.classpilot.organization.domain.model.SchoolClass;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "student_achievements", indexes = @Index(
        name = "idx_student_achievements_student_date", columnList = "student_user_id,achievement_date"))
public class StudentAchievement {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_user_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "awarded_by_user_id", nullable = false)
    private User awardedBy;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(length = 1000)
    private String description;

    @Column(name = "achievement_date", nullable = false)
    private LocalDate achievementDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected StudentAchievement() {
    }

    public StudentAchievement(
            SchoolClass schoolClass,
            User student,
            User awardedBy,
            String title,
            String category,
            String description,
            LocalDate achievementDate) {
        this.schoolClass = schoolClass;
        this.student = student;
        this.awardedBy = awardedBy;
        this.title = title.trim();
        this.category = category.trim();
        this.description = description == null || description.isBlank() ? null : description.trim();
        this.achievementDate = achievementDate;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
    }

    public String getId() { return id; }
    public SchoolClass getSchoolClass() { return schoolClass; }
    public User getStudent() { return student; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public LocalDate getAchievementDate() { return achievementDate; }
}
