package com.quire.document;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentClosureRepository extends JpaRepository<DocumentClosureEntity, DocumentClosureEntity.Pk> {

    List<DocumentClosureEntity> findByAncestorId(UUID ancestorId);

    List<DocumentClosureEntity> findByDescendantId(UUID descendantId);

    boolean existsByAncestorIdAndDescendantId(UUID ancestorId, UUID descendantId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            delete from document_closure
            where descendant_id in (
              select d from (
                select descendant_id as d from document_closure where ancestor_id = :docId
              ) sub
            )
            """, nativeQuery = true)
    void deleteSubtreeLinks(@Param("docId") UUID docId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            delete from document_closure
            where descendant_id in (
              select d from (
                select descendant_id as d from document_closure where ancestor_id = :docId
              ) sub
            )
            and ancestor_id in (
              select a from (
                select ancestor_id as a from document_closure
                where descendant_id = :docId and ancestor_id <> :docId
              ) anc
            )
            """, nativeQuery = true)
    void deleteAncestorLinksForSubtree(@Param("docId") UUID docId);
}
