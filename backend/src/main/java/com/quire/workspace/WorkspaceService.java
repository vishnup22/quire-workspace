package com.quire.workspace;

import com.quire.auth.AuthUser;
import com.quire.common.BadRequestException;
import com.quire.common.NotFoundException;
import com.quire.document.DocumentService;
import com.quire.user.MemberRole;
import com.quire.user.UserEntity;
import com.quire.user.UserRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final WorkspaceAccessService accessService;
    private final UserRepository userRepository;
    private final DocumentService documentService;

    public WorkspaceService(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            WorkspaceAccessService accessService,
            UserRepository userRepository,
            DocumentService documentService) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.accessService = accessService;
        this.userRepository = userRepository;
        this.documentService = documentService;
    }

    @Transactional(readOnly = true)
    public List<WorkspaceDto> listMine(AuthUser user) {
        return accessService.membershipsFor(user.id()).stream()
                .map(m -> new WorkspaceDto(
                        m.getWorkspace().getId().toString(),
                        m.getWorkspace().getName(),
                        m.getRole().name(),
                        m.getWorkspace().getOwner().getId().toString()
                ))
                .toList();
    }

    @Transactional
    public WorkspaceDto create(AuthUser user, CreateWorkspaceRequest request) {
        UserEntity owner = accessService.requireUser(user.id());
        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setName(request.name().trim());
        workspace.setOwner(owner);
        workspaceRepository.save(workspace);

        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(workspace.getId());
        member.setUserId(owner.getId());
        member.setRole(MemberRole.OWNER);
        memberRepository.save(member);

        documentService.createRootPage(workspace, "Getting started");

        return new WorkspaceDto(
                workspace.getId().toString(),
                workspace.getName(),
                MemberRole.OWNER.name(),
                owner.getId().toString()
        );
    }

    @Transactional(readOnly = true)
    public List<MemberDto> listMembers(AuthUser user, UUID workspaceId) {
        accessService.requireRead(workspaceId, user);
        return memberRepository.findByWorkspaceId(workspaceId).stream()
                .map(m -> {
                    UserEntity u = accessService.requireUser(m.getUserId());
                    return new MemberDto(u.getId().toString(), u.getEmail(), u.getDisplayName(), m.getRole().name());
                })
                .toList();
    }

    @Transactional
    public MemberDto addMember(AuthUser user, UUID workspaceId, AddMemberRequest request) {
        accessService.requireOwner(workspaceId, user);
        UserEntity invitee = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> new NotFoundException("User with that email not found — they must register first"));
        if (memberRepository.findByWorkspaceIdAndUserId(workspaceId, invitee.getId()).isPresent()) {
            throw new BadRequestException("User is already a member");
        }
        MemberRole role;
        try {
            role = MemberRole.valueOf(request.role().trim().toUpperCase());
        } catch (Exception e) {
            throw new BadRequestException("Role must be OWNER, EDITOR, or VIEWER");
        }
        if (role == MemberRole.OWNER) {
            throw new BadRequestException("Cannot assign OWNER via invite");
        }
        WorkspaceMemberEntity member = new WorkspaceMemberEntity();
        member.setWorkspaceId(workspaceId);
        member.setUserId(invitee.getId());
        member.setRole(role);
        memberRepository.save(member);
        return new MemberDto(invitee.getId().toString(), invitee.getEmail(), invitee.getDisplayName(), role.name());
    }

    public record CreateWorkspaceRequest(@NotBlank @Size(max = 120) String name) {
    }

    public record AddMemberRequest(
            @NotBlank String email,
            @NotBlank String role
    ) {
    }

    public record WorkspaceDto(String id, String name, String role, String ownerId) {
    }

    public record MemberDto(String userId, String email, String displayName, String role) {
    }
}
