package com.classpilot.shared.identity.infrastructure.persistence.repository;

import com.classpilot.shared.identity.domain.model.UserCredential;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserCredentialRepository
        extends JpaRepository<UserCredential, String> {

    Optional<UserCredential> findByUser_Id(String userId);

    @EntityGraph(attributePaths = "user")
    Optional<UserCredential> findByUser_Username(String username);

}