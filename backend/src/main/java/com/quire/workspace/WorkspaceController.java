package com.quire.workspace;

import com.quire.auth.AuthUser;
import com.quire.document.DocumentService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final DocumentService documentService;

    public WorkspaceController(WorkspaceService workspaceService, DocumentService documentService) {
        this.workspaceService = workspaceService;
        this.documentService = documentService;
    }

    @GetMapping
    public List<WorkspaceService.WorkspaceDto> list(@AuthenticationPrincipal AuthUser user) {
        return workspaceService.listMine(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceService.WorkspaceDto create(
            @AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody WorkspaceService.CreateWorkspaceRequest request) {
        return workspaceService.create(user, request);
    }

    @GetMapping("/{workspaceId}/tree")
    public List<DocumentService.TreeNodeDto> tree(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID workspaceId) {
        return documentService.getTree(user, workspaceId);
    }

    @GetMapping("/{workspaceId}/members")
    public List<WorkspaceService.MemberDto> members(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID workspaceId) {
        return workspaceService.listMembers(user, workspaceId);
    }

    @PostMapping("/{workspaceId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceService.MemberDto addMember(
            @AuthenticationPrincipal AuthUser user,
            @PathVariable UUID workspaceId,
            @Valid @RequestBody WorkspaceService.AddMemberRequest request) {
        return workspaceService.addMember(user, workspaceId, request);
    }
}
