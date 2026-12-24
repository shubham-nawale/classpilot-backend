package com.classpilot.shared.role.infrastructure;

import com.classpilot.shared.role.domain.RoleRequestMessage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRequestMessageRepository extends JpaRepository<RoleRequestMessage, String> {
    List<RoleRequestMessage> findByRoleRequestIdOrderByCreatedAtAsc(String roleRequestId);
}
