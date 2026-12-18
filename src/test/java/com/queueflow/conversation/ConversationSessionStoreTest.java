package com.queueflow.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueflow.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.mockito.Mockito.*;

/**
 * Regression test for a real bug: the same person can text two different clinics on the
 * platform from the same WhatsApp number, and their conversation states collided when
 * the Redis key was scoped by phone number alone - tenant B's reply got processed as an
 * answer to tenant A's in-progress booking. The key must include tenantId.
 */
@ExtendWith(MockitoExtension.class)
class ConversationSessionStoreTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
    }

    @Test
    void sameTenantSamePhoneUsesTheSameKey() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ConversationSessionStore store = new ConversationSessionStore(redisTemplate, new ObjectMapper());

        TenantContext.setTenantId(1L);
        store.save(new ConversationSession("919876500099"));
        TenantContext.setTenantId(1L);
        store.find("919876500099");

        verify(valueOperations).set(eq("conv:session:1:919876500099"), anyString(), any(Duration.class));
        verify(valueOperations).get("conv:session:1:919876500099");
    }

    @Test
    void differentTenantsSamePhoneUseDifferentKeys() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ConversationSessionStore store = new ConversationSessionStore(redisTemplate, new ObjectMapper());

        TenantContext.setTenantId(1L);
        store.save(new ConversationSession("919876500099"));

        TenantContext.setTenantId(2L);
        store.save(new ConversationSession("919876500099"));

        verify(valueOperations).set(eq("conv:session:1:919876500099"), anyString(), any(Duration.class));
        verify(valueOperations).set(eq("conv:session:2:919876500099"), anyString(), any(Duration.class));
    }

    @Test
    void clearUsesTheCurrentTenantsKey() {
        TenantContext.setTenantId(1L);
        ConversationSessionStore store = new ConversationSessionStore(redisTemplate, new ObjectMapper());

        store.clear("919876500099");

        verify(redisTemplate).delete("conv:session:1:919876500099");
    }
}
