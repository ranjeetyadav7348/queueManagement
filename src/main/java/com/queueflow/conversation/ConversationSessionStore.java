package com.queueflow.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueflow.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ConversationSessionStore {

    private static final Duration SESSION_TTL = Duration.ofMinutes(30);
    private static final String KEY_PREFIX = "conv:session:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public Optional<ConversationSession> find(String phoneNumber) {
        String json = redisTemplate.opsForValue().get(key(phoneNumber));
        return Optional.ofNullable(json).map(this::deserialize);
    }

    public ConversationSession getOrCreate(String phoneNumber) {
        return find(phoneNumber).orElseGet(() -> new ConversationSession(phoneNumber));
    }

    @SneakyThrows
    public void save(ConversationSession session) {
        String json = objectMapper.writeValueAsString(session);
        redisTemplate.opsForValue().set(key(session.getPhoneNumber()), json, SESSION_TTL);
    }

    public void clear(String phoneNumber) {
        redisTemplate.delete(key(phoneNumber));
    }

    @SneakyThrows
    private ConversationSession deserialize(String json) {
        return objectMapper.readValue(json, ConversationSession.class);
    }

    /**
     * Scoped by tenant, not just phone number: the same real person can text two
     * different clinics on the platform from the same WhatsApp number, and each clinic's
     * conversation state has to be fully independent - a real bug once had these collide,
     * where tenant B's messages got silently processed as replies to tenant A's
     * in-progress session. TenantContext is always set by this point (the webhook
     * controller sets it before ever calling into ConversationEngine).
     */
    private String key(String phoneNumber) {
        return KEY_PREFIX + TenantContext.getTenantId() + ":" + phoneNumber;
    }
}
