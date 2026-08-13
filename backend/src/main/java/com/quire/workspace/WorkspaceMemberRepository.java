package com.quire.workspace;

import com.quire.user.MemberRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMemberEntity, WorkspaceMemberEntity.Pk> {

    List<WorkspaceMemberEntity> findByUserId(UUID userId);

    List<WorkspaceMemberEntity> findByWorkspaceId(UUID workspaceId);

    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);

    @Query("select m from WorkspaceMemberEntity m join fetch m.workspace w join fetch w.owner where m.userId = :userId")
    List<WorkspaceMemberEntity> findWithWorkspaceByUserId(@Param("userId") UUID userId);

    boolean existsByWorkspaceIdAndUserIdAndRoleIn(UUID workspaceId, UUID userId, List<MemberRole> roles);
}
