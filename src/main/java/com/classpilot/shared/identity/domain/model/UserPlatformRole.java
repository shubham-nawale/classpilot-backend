package com.classpilot.shared.identity.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(
        name = "user_platform_roles",
        indexes = @Index(name = "idx_user_platform_roles_role", columnList = "platform_role_id"))
public class UserPlatformRole {

    @EmbeddedId
    private UserPlatformRoleId id;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_platform_roles_user"))
    private User user;

    @MapsId("platformRoleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "platform_role_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_user_platform_roles_role"))
    private PlatformRole platformRole;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    protected UserPlatformRole() {
    }

    @Embeddable
    public static class UserPlatformRoleId implements Serializable {

        @Column(name = "user_id", nullable = false, length = 36)
        private String userId;

        @Column(name = "platform_role_id", nullable = false, length = 36)
        private String platformRoleId;

        protected UserPlatformRoleId() {
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof UserPlatformRoleId that)) {
                return false;
            }
            return Objects.equals(userId, that.userId)
                    && Objects.equals(platformRoleId, that.platformRoleId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, platformRoleId);
        }
    }
}
