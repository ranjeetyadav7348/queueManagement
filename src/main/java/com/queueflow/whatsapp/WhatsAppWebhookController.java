package com.queueflow.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueflow.config.QueueflowProperties;
import com.queueflow.conversation.ConversationEngine;
import com.queueflow.tenant.Tenant;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/webhook/whatsapp")
@RequiredArgsConstructor
@Slf4j
public class WhatsAppWebhookController {

    private final QueueflowProperties properties;
    private final WhatsAppSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;
    private final ConversationEngine conversationEngine;
    private final TenantRepository tenantRepository;

    /** Meta's one-time webhook URL verification handshake. */
    @GetMapping
    public ResponseEntity<String> verify(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge) {

        log.info("Webhook verification handshake received: mode={}", mode);
        if ("subscribe".equals(mode) && properties.whatsapp().verifyToken().equals(verifyToken)) {
            log.info("Webhook verification succeeded");
            return ResponseEntity.ok(challenge);
        }
        log.warn("Webhook verification failed: mode={}, token matched={}", mode, properties.whatsapp().verifyToken().equals(verifyToken));
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @PostMapping
    public ResponseEntity<Void> receive(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature) {

        if (!signatureVerifier.isValid(rawBody, signature)) {
            log.warn("Rejected webhook delivery with invalid signature");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            WebhookPayload payload = objectMapper.readValue(rawBody, WebhookPayload.class);
            var groups = InboundMessage.groupsFromPayload(payload);
            log.info("Webhook delivery received: {} message group(s)", groups.size());
            for (InboundMessage.ValueGroup group : groups) {
                routeGroupToTenant(group);
            }
        } catch (Exception e) {
            log.error("Failed to process inbound WhatsApp webhook payload", e);
        }

        // Meta requires a fast 200 regardless of downstream processing outcome, or it will retry/disable the webhook.
        return ResponseEntity.ok().build();
    }

    private void routeGroupToTenant(InboundMessage.ValueGroup group) {
        if (group.phoneNumberId() == null) {
            log.warn("Webhook message batch had no phone_number_id in metadata, dropping {} message(s)", group.messages().size());
            return;
        }
        Tenant tenant = tenantRepository.findByWhatsappPhoneNumberId(group.phoneNumberId()).orElse(null);
        if (tenant == null) {
            log.warn("No tenant registered for WhatsApp phone_number_id {}, dropping {} message(s)",
                    group.phoneNumberId(), group.messages().size());
            return;
        }
        log.info("Routing {} message(s) to tenant {} ({})", group.messages().size(), tenant.getId(), tenant.getName());
        TenantContext.setTenantId(tenant.getId());
        try {
            group.messages().forEach(conversationEngine::handleInbound);
        } finally {
            TenantContext.clear();
        }
    }
}
