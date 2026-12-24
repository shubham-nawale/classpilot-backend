package com.classpilot.shared.role.domain;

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
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "role_request_messages", indexes = @Index(
        name = "idx_role_request_messages_request_created",
        columnList = "role_request_id,created_at"))
public class RoleRequestMessage {

    @Id
    @Column(name = "id", nullable = false, updatable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_request_id", nullable = false)
    private RoleRequest roleRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_user_id")
    private User author;

    @Column(name = "author_name", nullable = false, length = 80)
    private String authorName;

    @Column(name = "message", nullable = false, length = 2000)
    private String message;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RoleRequestMessage() {
    }

    public RoleRequestMessage(RoleRequest roleRequest, User author, String authorName, String message) {
        this.roleRequest = roleRequest;
        this.author = author;
        this.authorName = authorName;
        this.message = message;
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) id = UUID.randomUUID().toString();
        if (createdAt == null) createdAt = Instant.now();
    }

    public String getId() { return id; }
    public RoleRequest getRoleRequest() { return roleRequest; }
    public User getAuthor() { return author; }
    public String getAuthorName() { return authorName; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
