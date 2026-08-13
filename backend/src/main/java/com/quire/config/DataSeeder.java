package com.quire.config;

import com.quire.document.DocumentEntity;
import com.quire.document.DocumentService;
import com.quire.user.MemberRole;
import com.quire.user.UserEntity;
import com.quire.user.UserRepository;
import com.quire.workspace.WorkspaceEntity;
import com.quire.workspace.WorkspaceMemberEntity;
import com.quire.workspace.WorkspaceMemberRepository;
import com.quire.workspace.WorkspaceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final boolean enabled;
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final DocumentService documentService;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(
            @Value("${quire.seed.enabled:true}") boolean enabled,
            UserRepository userRepository,
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            DocumentService documentService,
            PasswordEncoder passwordEncoder) {
        this.enabled = enabled;
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.documentService = documentService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled || userRepository.count() > 0) {
            return;
        }

        UserEntity ada = user("ada@quire.dev", "Ada Lovelace", "password123");
        UserEntity alan = user("alan@quire.dev", "Alan Turing", "password123");

        WorkspaceEntity workspace = new WorkspaceEntity();
        workspace.setName("Quire Demo");
        workspace.setOwner(ada);
        workspaceRepository.save(workspace);

        member(workspace, ada, MemberRole.OWNER);
        member(workspace, alan, MemberRole.EDITOR);

        DocumentEntity root = documentService.createRootPage(workspace, "Welcome to Quire");
        var product = documentService.create(
                new com.quire.auth.AuthUser(ada.getId(), ada.getEmail(), ada.getDisplayName()),
                new DocumentService.CreateDocumentRequest(
                        workspace.getId().toString(),
                        "Product notes",
                        root.getId().toString()
                )
        );
        documentService.create(
                new com.quire.auth.AuthUser(ada.getId(), ada.getEmail(), ada.getDisplayName()),
                new DocumentService.CreateDocumentRequest(
                        workspace.getId().toString(),
                        "Engineering",
                        root.getId().toString()
                )
        );
        documentService.create(
                new com.quire.auth.AuthUser(ada.getId(), ada.getEmail(), ada.getDisplayName()),
                new DocumentService.CreateDocumentRequest(
                        workspace.getId().toString(),
                        "Realtime sync design",
                        product.id()
                )
        );

        log.info("Seeded demo users ada@quire.dev / alan@quire.dev (password123) and workspace '{}'", workspace.getName());
    }

    private UserEntity user(String email, String name, String password) {
        UserEntity u = new UserEntity();
        u.setEmail(email);
        u.setDisplayName(name);
        u.setPasswordHash(passwordEncoder.encode(password));
        return userRepository.save(u);
    }

    private void member(WorkspaceEntity workspace, UserEntity user, MemberRole role) {
        WorkspaceMemberEntity m = new WorkspaceMemberEntity();
        m.setWorkspaceId(workspace.getId());
        m.setUserId(user.getId());
        m.setRole(role);
        memberRepository.save(m);
    }
}
