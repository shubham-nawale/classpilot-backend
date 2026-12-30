package com.classpilot.shared.identity.domain.model;

import com.classpilot.organization.domain.model.Institution;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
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
import java.util.UUID;

@Entity
@Table(
        name = "institution_memberships",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_inst_memberships_institution_user",
                columnNames = {"institution_id", "user_id"}),
        indexes = {
                @Index(name = "idx_inst_memberships_user_status", columnList = "user_id,status"),
                @Index(name = "idx_inst_memberships_institution_status", columnList = "institution_id,status")
        })
public class InstitutionMembership {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "institution_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_inst_memberships_institution"))
    private Institution institution;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_inst_memberships_user"))
    private User user;

    @Column(name = "role", nullable = false, length = 40)
    private String role;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected InstitutionMembership() {
    }

    public InstitutionMembership(Institution institution, User user, String role) {
        this.institution = institution;
        this.user = user;
        this.role = role;
        this.status = "ACTIVE";
    }

    public String getRole() {
        return role;
    }

    public String getStatus() {
        return status;
    }

    public User getUser() {
        return user;
    }

    public Institution getInstitution() {
        return institution;
    }

    public Long getVersion() {
        return version;
    }

    public void grantRole(String role) {
        this.role = role;
        this.status = "ACTIVE";
    }

    public void revoke() {
        this.status = "REMOVED";
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        if (joinedAt == null) {
            joinedAt = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = "ACTIVE";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
