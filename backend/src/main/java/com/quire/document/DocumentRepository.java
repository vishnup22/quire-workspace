package com.quire.document;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    List<DocumentEntity> findByWorkspaceIdOrderByPositionAsc(UUID workspaceId);

    @Query("select coalesce(max(d.position), 0) from DocumentEntity d where d.workspace.id = :workspaceId and "
            + "((:parentId is null and d.parentId is null) or d.parentId = :parentId)")
    double findMaxPosition(@Param("workspaceId") UUID workspaceId, @Param("parentId") UUID parentId);

    long countByWorkspaceId(UUID workspaceId);
}
