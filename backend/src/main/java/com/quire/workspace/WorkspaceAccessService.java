package com.quire.workspace;

import com.quire.auth.AuthUser;
import com.quire.common.ForbiddenException;
import com.quire.common.NotFoundException;
import com.quire.user.MemberRole;
import com.quire.user.UserEntity;
import com.quire.user.UserRepository;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkspaceAccessService {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;

    public WorkspaceAccessService(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public WorkspaceEntity requireWorkspace(UUID workspaceId) {
        return workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> new NotFoundException("Workspace not found"));
    }

    @Transactional(readOnly = true)
    public MemberRole requireRole(UUID workspaceId, UUID userId, Set<MemberRole> allowed) {
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> new ForbiddenException("Not a member of this workspace"));
        if (!allowed.contains(member.getRole())) {
            throw new ForbiddenException("Insufficient permissions");
        }
        return member.getRole();
    }

    public void requireRead(UUID workspaceId, AuthUser user) {
        requireRole(workspaceId, user.id(), EnumSet.allOf(MemberRole.class));
    }

    public void requireEdit(UUID workspaceId, AuthUser user) {
        requireRole(workspaceId, user.id(), EnumSet.of(MemberRole.OWNER, MemberRole.EDITOR));
    }

    public void requireOwner(UUID workspaceId, AuthUser user) {
        requireRole(workspaceId, user.id(), EnumSet.of(MemberRole.OWNER));
    }

    @Transactional(readOnly = true)
    public UserEntity requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public List<WorkspaceMemberEntity> membershipsFor(UUID userId) {
        return memberRepository.findWithWorkspaceByUserId(userId);
    }
}
