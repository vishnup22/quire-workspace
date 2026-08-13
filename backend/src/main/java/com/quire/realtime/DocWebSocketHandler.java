package com.quire.realtime;

import com.quire.auth.JwtService;
import com.quire.document.DocumentEntity;
import com.quire.document.DocumentService;
import com.quire.user.MemberRole;
import com.quire.workspace.WorkspaceAccessService;
import io.jsonwebtoken.Claims;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Binary protocol (custom, Yjs-friendly):
 *  1 = SNAPSHOT (server -> client): full Yjs state update bytes
 *  2 = UPDATE   (bidirectional):    Yjs update to relay
 *  3 = AWARENESS(bidirectional):    awareness/cursor payload
 *  4 = PERSIST  (client -> server): full Yjs state to store in Postgres
 */
@Component
public class DocWebSocketHandler extends BinaryWebSocketHandler {

    public static final byte TYPE_SNAPSHOT = 1;
    public static final byte TYPE_UPDATE = 2;
    public static final byte TYPE_AWARENESS = 3;
    public static final byte TYPE_PERSIST = 4;

    private static final Logger log = LoggerFactory.getLogger(DocWebSocketHandler.class);

    private final JwtService jwtService;
    private final DocumentService documentService;
    private final WorkspaceAccessService accessService;
    private final DocRealtimeHub hub;
    private final Map<String, SessionState> states = new ConcurrentHashMap<>();

    public DocWebSocketHandler(
            JwtService jwtService,
            DocumentService documentService,
            WorkspaceAccessService accessService,
            DocRealtimeHub hub) {
        this.jwtService = jwtService;
        this.documentService = documentService;
        this.accessService = accessService;
        this.hub = hub;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        var params = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
        String token = params.getFirst("token");
        String docIdParam = params.getFirst("documentId");
        if (token == null || docIdParam == null) {
            session.close(CloseStatus.BAD_DATA.withReason("token and documentId required"));
            return;
        }

        Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (Exception e) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("invalid token"));
            return;
        }

        UUID userId = UUID.fromString(claims.getSubject());
        String displayName = claims.get("name", String.class);
        UUID documentId = UUID.fromString(docIdParam);

        DocumentEntity doc;
        try {
            doc = documentService.requireDoc(documentId);
            accessService.requireRole(
                    doc.getWorkspace().getId(),
                    userId,
                    EnumSet.allOf(MemberRole.class)
            );
        } catch (Exception e) {
            session.close(CloseStatus.NOT_ACCEPTABLE.withReason("access denied"));
            return;
        }

        boolean canEdit = accessService.requireRole(
                doc.getWorkspace().getId(),
                userId,
                EnumSet.of(MemberRole.OWNER, MemberRole.EDITOR, MemberRole.VIEWER)
        ) != MemberRole.VIEWER;

        // Re-check edit properly
        try {
            accessService.requireRole(
                    doc.getWorkspace().getId(),
                    userId,
                    EnumSet.of(MemberRole.OWNER, MemberRole.EDITOR)
            );
            canEdit = true;
        } catch (Exception e) {
            canEdit = false;
        }

        SessionState state = new SessionState(documentId, userId, displayName, canEdit);
        states.put(session.getId(), state);
        hub.join(documentId, session);

        byte[] snapshot = doc.getYjsSnapshot();
        if (snapshot != null && snapshot.length > 0) {
            session.sendMessage(new BinaryMessage(frame(TYPE_SNAPSHOT, snapshot)));
        }

        log.info("WS connected user={} doc={} edit={}", displayName, documentId, canEdit);
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) throws Exception {
        SessionState state = states.get(session.getId());
        if (state == null) {
            return;
        }
        ByteBuffer buf = message.getPayload();
        if (buf.remaining() < 1) {
            return;
        }
        byte type = buf.get();
        byte[] payload = new byte[buf.remaining()];
        buf.get(payload);

        switch (type) {
            case TYPE_UPDATE -> {
                if (!state.canEdit()) {
                    return;
                }
                hub.publish(state.documentId(), frame(TYPE_UPDATE, payload), session);
            }
            case TYPE_AWARENESS -> hub.publish(state.documentId(), frame(TYPE_AWARENESS, payload), session);
            case TYPE_PERSIST -> {
                if (!state.canEdit()) {
                    return;
                }
                documentService.saveSnapshot(state.documentId(), payload);
            }
            default -> log.debug("Unknown WS frame type {}", type);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        SessionState state = states.remove(session.getId());
        if (state != null) {
            hub.leave(state.documentId(), session);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws IOException {
        log.debug("WS error {}: {}", session.getId(), exception.getMessage());
        session.close(CloseStatus.SERVER_ERROR);
    }

    public static byte[] frame(byte type, byte[] payload) {
        byte[] out = new byte[1 + payload.length];
        out[0] = type;
        System.arraycopy(payload, 0, out, 1, payload.length);
        return out;
    }

    public record SessionState(UUID documentId, UUID userId, String displayName, boolean canEdit) {
    }
}
