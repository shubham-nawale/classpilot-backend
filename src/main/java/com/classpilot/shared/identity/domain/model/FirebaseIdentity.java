package com.classpilot.shared.identity.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "firebase_identities",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_firebase_identities_user",
                columnNames = "user_id"))
public class FirebaseIdentity {

    @Id
    @Column(name = "firebase_uid", nullable = false, updatable = false, length = 128)
    private String firebaseUid;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_firebase_identities_user"))
    private User user;

    @Column(name = "provider_id", nullable = false, length = 32)
    private String providerId;

    protected FirebaseIdentity() {
    }

    public FirebaseIdentity(String firebaseUid, User user, String providerId) {
        this.firebaseUid = firebaseUid;
        this.user = user;
        this.providerId = providerId;
    }

    public String getFirebaseUid() {
        return firebaseUid;
    }

    public User getUser() {
        return user;
    }

    public String getProviderId() {
        return providerId;
    }
}
