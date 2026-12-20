package com.queueflow.whatsapp;

import com.queueflow.conversation.ConversationEngine;
import com.queueflow.tenant.Tenant;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Looks up which tenant owns a given provider-side sender identifier (Meta's phone_number_id
 * or Twilio's "whatsapp:+1..." from-number - both live in the same Tenant.whatsappPhoneNumberId
 * column, see QueueflowProperties.Twilio) and dispatches its messages into the conversation
 * engine under that tenant's RLS context. Shared by both webhook controllers so this lookup
 * and TenantContext bookkeeping only exists once.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InboundMessageRouter {

    private final TenantRepository tenantRepository;
    private final ConversationEngine conversationEngine;

    public void route(String providerSenderId, List<InboundMessage> messages) {
        if (providerSenderId == null) {
            log.warn("Webhook message batch had no sender identifier, dropping {} message(s)", messages.size());
            return;
        }
        Tenant tenant = tenantRepository.findByWhatsappPhoneNumberId(providerSenderId).orElse(null);
        if (tenant == null) {
            log.warn("No tenant registered for WhatsApp sender id {}, dropping {} message(s)", providerSenderId, messages.size());
            return;
        }
        log.info("Routing {} message(s) to tenant {} ({})", messages.size(), tenant.getId(), tenant.getName());
        TenantContext.setTenantId(tenant.getId());
        try {
            messages.forEach(conversationEngine::handleInbound);
        } finally {
            TenantContext.clear();
        }
    }
}
