package com.quire.realtime;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * Fan-out document realtime frames across WebSocket sessions and Redis Pub/Sub
 * so multiple Spring Boot instances stay in sync.
 */
@Component
public class DocRealtimeHub implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(DocRealtimeHub.class);
    public static final String CHANNEL_PREFIX = "quire:doc:";

    private final StringRedisTemplate redis;
    private final String instanceId = UUID.randomUUID().toString();
    private final Map<UUID, CopyOnWriteArraySet<WebSocketSession>> rooms = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> subscribed = new ConcurrentHashMap<>();
    private final RedisMessageListenerContainer listenerContainer;

    public DocRealtimeHub(StringRedisTemplate redis, RedisMessageListenerContainer listenerContainer) {
        this.redis = redis;
        this.listenerContainer = listenerContainer;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void join(UUID documentId, WebSocketSession session) {
        rooms.computeIfAbsent(documentId, id -> new CopyOnWriteArraySet<>()).add(session);
        subscribed.computeIfAbsent(documentId, id -> {
            listenerContainer.addMessageListener(this, new ChannelTopic(CHANNEL_PREFIX + id));
            return true;
        });
    }

    public void leave(UUID documentId, WebSocketSession session) {
        CopyOnWriteArraySet<WebSocketSession> set = rooms.get(documentId);
        if (set != null) {
            set.remove(session);
            if (set.isEmpty()) {
                rooms.remove(documentId);
            }
        }
    }

    public void publish(UUID documentId, byte[] payload, WebSocketSession origin) {
        broadcastLocal(documentId, payload, origin);
        String envelope = instanceId + "|" + Base64.getEncoder().encodeToString(payload);
        redis.convertAndSend(CHANNEL_PREFIX + documentId, envelope);
    }

    public void broadcastLocal(UUID documentId, byte[] payload, WebSocketSession exclude) {
        CopyOnWriteArraySet<WebSocketSession> set = rooms.get(documentId);
        if (set == null) {
            return;
        }
        BinaryMessage message = new BinaryMessage(payload);
        for (WebSocketSession session : set) {
            if (exclude != null && session.getId().equals(exclude.getId())) {
                continue;
            }
            if (!session.isOpen()) {
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(message);
                }
            } catch (Exception e) {
                log.debug("Failed to send to session {}: {}", session.getId(), e.getMessage());
            }
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel());
        if (!channel.startsWith(CHANNEL_PREFIX)) {
            return;
        }
        UUID documentId = UUID.fromString(channel.substring(CHANNEL_PREFIX.length()));
        String body = new String(message.getBody());
        int sep = body.indexOf('|');
        if (sep < 0) {
            return;
        }
        String originInstance = body.substring(0, sep);
        if (instanceId.equals(originInstance)) {
            return;
        }
        byte[] payload = Base64.getDecoder().decode(body.substring(sep + 1));
        broadcastLocal(documentId, payload, null);
    }
}
