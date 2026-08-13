package com.quire.document;

import com.quire.auth.AuthUser;
import com.quire.common.BadRequestException;
import com.quire.common.NotFoundException;
import com.quire.workspace.WorkspaceAccessService;
import com.quire.workspace.WorkspaceEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentClosureRepository closureRepository;
    private final WorkspaceAccessService accessService;

    public DocumentService(
            DocumentRepository documentRepository,
            DocumentClosureRepository closureRepository,
            WorkspaceAccessService accessService) {
        this.documentRepository = documentRepository;
        this.closureRepository = closureRepository;
        this.accessService = accessService;
    }

    @Transactional
    public DocumentEntity createRootPage(WorkspaceEntity workspace, String title) {
        DocumentEntity doc = new DocumentEntity();
        doc.setWorkspace(workspace);
        doc.setTitle(title);
        doc.setParentId(null);
        doc.setPosition(1);
        documentRepository.save(doc);
        insertClosureForNewNode(doc.getId(), null);
        return doc;
    }

    @Transactional(readOnly = true)
    public List<TreeNodeDto> getTree(AuthUser user, UUID workspaceId) {
        accessService.requireRead(workspaceId, user);
        List<DocumentEntity> docs = documentRepository.findByWorkspaceIdOrderByPositionAsc(workspaceId);
        Map<UUID, TreeNodeDto> nodes = new LinkedHashMap<>();
        for (DocumentEntity d : docs) {
            nodes.put(d.getId(), new TreeNodeDto(
                    d.getId().toString(),
                    d.getTitle(),
                    d.getParentId() == null ? null : d.getParentId().toString(),
                    d.getPosition(),
                    new ArrayList<>()
            ));
        }
        List<TreeNodeDto> roots = new ArrayList<>();
        for (TreeNodeDto node : nodes.values()) {
            if (node.parentId() == null) {
                roots.add(node);
            } else {
                TreeNodeDto parent = nodes.get(UUID.fromString(node.parentId()));
                if (parent != null) {
                    parent.children().add(node);
                } else {
                    roots.add(node);
                }
            }
        }
        sortRecursive(roots);
        return roots;
    }

    private void sortRecursive(List<TreeNodeDto> nodes) {
        nodes.sort(Comparator.comparingDouble(TreeNodeDto::position));
        for (TreeNodeDto n : nodes) {
            sortRecursive(n.children());
        }
    }

    @Transactional
    public DocumentDto create(AuthUser user, CreateDocumentRequest request) {
        UUID workspaceId = UUID.fromString(request.workspaceId());
        accessService.requireEdit(workspaceId, user);
        WorkspaceEntity workspace = accessService.requireWorkspace(workspaceId);

        UUID parentId = request.parentId() == null || request.parentId().isBlank()
                ? null
                : UUID.fromString(request.parentId());
        if (parentId != null) {
            DocumentEntity parent = requireDoc(parentId);
            if (!parent.getWorkspace().getId().equals(workspaceId)) {
                throw new BadRequestException("Parent document is in another workspace");
            }
        }

        double position = documentRepository.findMaxPosition(workspaceId, parentId) + 1;
        DocumentEntity doc = new DocumentEntity();
        doc.setWorkspace(workspace);
        doc.setTitle(request.title().trim());
        doc.setParentId(parentId);
        doc.setPosition(position);
        documentRepository.save(doc);
        insertClosureForNewNode(doc.getId(), parentId);
        return toDto(doc, false);
    }

    @Transactional
    public DocumentDto update(AuthUser user, UUID documentId, UpdateDocumentRequest request) {
        DocumentEntity doc = requireDoc(documentId);
        accessService.requireEdit(doc.getWorkspace().getId(), user);
        if (request.title() != null && !request.title().isBlank()) {
            doc.setTitle(request.title().trim());
        }
        doc.setUpdatedAt(Instant.now());
        return toDto(doc, false);
    }

    @Transactional
    public void delete(AuthUser user, UUID documentId) {
        DocumentEntity doc = requireDoc(documentId);
        accessService.requireEdit(doc.getWorkspace().getId(), user);

        List<UUID> subtree = closureRepository.findByAncestorId(documentId).stream()
                .map(DocumentClosureEntity::getDescendantId)
                .collect(Collectors.toList());

        closureRepository.deleteSubtreeLinks(documentId);
        for (UUID id : subtree) {
            documentRepository.deleteById(id);
        }
    }

    @Transactional
    public DocumentDto move(AuthUser user, UUID documentId, MoveDocumentRequest request) {
        DocumentEntity doc = requireDoc(documentId);
        accessService.requireEdit(doc.getWorkspace().getId(), user);

        UUID newParentId = request.parentId() == null || request.parentId().isBlank()
                ? null
                : UUID.fromString(request.parentId());

        if (newParentId != null) {
            if (newParentId.equals(documentId)) {
                throw new BadRequestException("Cannot move a document under itself");
            }
            DocumentEntity newParent = requireDoc(newParentId);
            if (!newParent.getWorkspace().getId().equals(doc.getWorkspace().getId())) {
                throw new BadRequestException("Cannot move across workspaces");
            }
            if (closureRepository.existsByAncestorIdAndDescendantId(documentId, newParentId)) {
                throw new BadRequestException("Cannot move a document under its descendant");
            }
        }

        // Detach subtree from old ancestors
        closureRepository.deleteAncestorLinksForSubtree(documentId);

        doc.setParentId(newParentId);
        if (request.position() != null) {
            doc.setPosition(request.position());
        } else {
            doc.setPosition(documentRepository.findMaxPosition(doc.getWorkspace().getId(), newParentId) + 1);
        }
        doc.setUpdatedAt(Instant.now());

        // Reattach under new parent: for each ancestor of new parent (incl self), link to each descendant of moved node
        List<DocumentClosureEntity> subtree = closureRepository.findByAncestorId(documentId);
        List<DocumentClosureEntity> newLinks = new ArrayList<>();
        if (newParentId != null) {
            List<DocumentClosureEntity> parentAncestors = closureRepository.findByDescendantId(newParentId);
            for (DocumentClosureEntity ancestor : parentAncestors) {
                for (DocumentClosureEntity desc : subtree) {
                    newLinks.add(new DocumentClosureEntity(
                            ancestor.getAncestorId(),
                            desc.getDescendantId(),
                            ancestor.getDepth() + desc.getDepth() + 1
                    ));
                }
            }
        }
        closureRepository.saveAll(newLinks);
        return toDto(doc, false);
    }

    @Transactional(readOnly = true)
    public DocumentDto get(AuthUser user, UUID documentId) {
        DocumentEntity doc = requireDoc(documentId);
        accessService.requireRead(doc.getWorkspace().getId(), user);
        return toDto(doc, true);
    }

    @Transactional
    public void saveSnapshot(UUID documentId, byte[] snapshot) {
        DocumentEntity doc = requireDoc(documentId);
        doc.setYjsSnapshot(snapshot);
        doc.setUpdatedAt(Instant.now());
    }

    @Transactional(readOnly = true)
    public byte[] loadSnapshot(UUID documentId) {
        DocumentEntity doc = requireDoc(documentId);
        return doc.getYjsSnapshot();
    }

    @Transactional(readOnly = true)
    public DocumentEntity requireDoc(UUID documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new NotFoundException("Document not found"));
    }

    private void insertClosureForNewNode(UUID nodeId, UUID parentId) {
        List<DocumentClosureEntity> rows = new ArrayList<>();
        rows.add(new DocumentClosureEntity(nodeId, nodeId, 0));
        if (parentId != null) {
            for (DocumentClosureEntity ancestor : closureRepository.findByDescendantId(parentId)) {
                rows.add(new DocumentClosureEntity(
                        ancestor.getAncestorId(),
                        nodeId,
                        ancestor.getDepth() + 1
                ));
            }
        }
        closureRepository.saveAll(rows);
    }

    private DocumentDto toDto(DocumentEntity doc, boolean includeSnapshot) {
        String snapshot = null;
        if (includeSnapshot && doc.getYjsSnapshot() != null && doc.getYjsSnapshot().length > 0) {
            snapshot = Base64.getEncoder().encodeToString(doc.getYjsSnapshot());
        }
        return new DocumentDto(
                doc.getId().toString(),
                doc.getWorkspace().getId().toString(),
                doc.getTitle(),
                doc.getParentId() == null ? null : doc.getParentId().toString(),
                doc.getPosition(),
                snapshot,
                doc.getUpdatedAt().toString()
        );
    }

    public record TreeNodeDto(
            String id,
            String title,
            String parentId,
            double position,
            List<TreeNodeDto> children
    ) {
    }

    public record DocumentDto(
            String id,
            String workspaceId,
            String title,
            String parentId,
            double position,
            String yjsSnapshotBase64,
            String updatedAt
    ) {
    }

    public record CreateDocumentRequest(
            @NotBlank String workspaceId,
            @NotBlank @Size(max = 200) String title,
            String parentId
    ) {
    }

    public record UpdateDocumentRequest(@Size(max = 200) String title) {
    }

    public record MoveDocumentRequest(String parentId, Double position) {
    }
}
