package com.classpilot.shared.identity.domain.model;

import com.classpilot.shared.identity.domain.enums.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_users_username",
                        columnNames = "username"
                ),
                @UniqueConstraint(
                        name = "uk_users_email",
                        columnNames = "email"
                )
        }
)
public class User {

    @Id
    @Column(
            name = "id",
            nullable = false,
            updatable = false,
            length = 36
    )
    private String id;

    @Column(
            name = "username",
            nullable = false,
            length = 80
    )
    private String username;

    @Column(
            name = "email",
            length = 254
    )
    private String email;

    @Column(
            name = "display_name",
            nullable = false,
            length = 150
    )
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "status",
            nullable = false,
            length = 20
    )
    private UserStatus status;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(
            name = "updated_at",
            nullable = false
    )
    private Instant updatedAt;

    @Version
    @Column(
            name = "version",
            nullable = false
    )
    private Long version;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    protected User() {
        // Required by JPA.
    }

    public User(
            String username,
            String email,
            String displayName
    ) {
        this.id = UUID.randomUUID().toString();
        this.username = normalizeUsername(username);
        this.email = normalizeEmail(email);
        this.displayName = validateDisplayName(displayName);
        this.status = UserStatus.ACTIVE;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (id == null) {
            id = UUID.randomUUID().toString();
        }

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        if (status == null) {
            status = UserStatus.ACTIVE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public void updateDisplayName(String displayName) {
        this.displayName = validateDisplayName(displayName);
    }

    public void changeStatus(UserStatus status) {
        if (status == null) {
            throw new IllegalArgumentException(
                    "User status is required"
            );
        }

        this.status = status;
    }

    private static String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username is required"
            );
        }

        String normalized = username.trim()
                .toLowerCase(Locale.ROOT);

        if (normalized.length() > 80) {
            throw new IllegalArgumentException(
                    "Username must not exceed 80 characters"
            );
        }

        return normalized;
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }

        String normalized = email.trim()
                .toLowerCase(Locale.ROOT);

        if (normalized.length() > 254) {
            throw new IllegalArgumentException(
                    "Email must not exceed 254 characters"
            );
        }

        return normalized;
    }

    private static String validateDisplayName(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException(
                    "Display name is required"
            );
        }

        String normalized = displayName.trim();

        if (normalized.length() > 150) {
            throw new IllegalArgumentException(
                    "Display name must not exceed 150 characters"
            );
        }

        return normalized;
    }

    public String getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public boolean mustChangePassword() {
        return mustChangePassword;
    }

    public void requirePasswordChange() {
        mustChangePassword = true;
    }

    public void completePasswordChange() {
        mustChangePassword = false;
    }
}