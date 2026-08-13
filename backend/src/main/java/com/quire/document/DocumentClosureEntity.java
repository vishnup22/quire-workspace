package com.quire.document;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "document_closure", indexes = {
        @Index(name = "idx_closure_ancestor", columnList = "ancestor_id"),
        @Index(name = "idx_closure_descendant", columnList = "descendant_id")
})
@IdClass(DocumentClosureEntity.Pk.class)
public class DocumentClosureEntity {

    @Id
    @Column(name = "ancestor_id", nullable = false)
    private UUID ancestorId;

    @Id
    @Column(name = "descendant_id", nullable = false)
    private UUID descendantId;

    @Column(nullable = false)
    private int depth;

    public DocumentClosureEntity() {
    }

    public DocumentClosureEntity(UUID ancestorId, UUID descendantId, int depth) {
        this.ancestorId = ancestorId;
        this.descendantId = descendantId;
        this.depth = depth;
    }

    public UUID getAncestorId() {
        return ancestorId;
    }

    public void setAncestorId(UUID ancestorId) {
        this.ancestorId = ancestorId;
    }

    public UUID getDescendantId() {
        return descendantId;
    }

    public void setDescendantId(UUID descendantId) {
        this.descendantId = descendantId;
    }

    public int getDepth() {
        return depth;
    }

    public void setDepth(int depth) {
        this.depth = depth;
    }

    public static class Pk implements Serializable {
        private UUID ancestorId;
        private UUID descendantId;

        public Pk() {
        }

        public Pk(UUID ancestorId, UUID descendantId) {
            this.ancestorId = ancestorId;
            this.descendantId = descendantId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pk pk)) return false;
            return Objects.equals(ancestorId, pk.ancestorId) && Objects.equals(descendantId, pk.descendantId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ancestorId, descendantId);
        }
    }
}
