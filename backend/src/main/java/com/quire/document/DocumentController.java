package com.quire.document;

import com.quire.auth.AuthUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentService.DocumentDto create(
            @AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody DocumentService.CreateDocumentRequest request) {
        return documentService.create(user, request);
    }

    @GetMapping("/{documentId}")
    public DocumentService.DocumentDto get(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID documentId) {
        return documentService.get(user, documentId);
    }

    @PatchMapping("/{documentId}")
    public DocumentService.DocumentDto update(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID documentId,
            @Valid @RequestBody DocumentService.UpdateDocumentRequest request) {
        return documentService.update(user, documentId, request);
    }

    @DeleteMapping("/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID documentId) {
        documentService.delete(user, documentId);
    }

    @PostMapping("/{documentId}/move")
    public DocumentService.DocumentDto move(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID documentId,
            @Valid @RequestBody DocumentService.MoveDocumentRequest request) {
        return documentService.move(user, documentId, request);
    }
}
