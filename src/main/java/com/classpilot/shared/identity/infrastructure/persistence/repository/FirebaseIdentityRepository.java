package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.FirebaseIdentity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FirebaseIdentityRepository extends JpaRepository<FirebaseIdentity, String> {
}
