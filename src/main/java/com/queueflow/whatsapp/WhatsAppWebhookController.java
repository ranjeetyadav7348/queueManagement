package com.queueflow.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueflow.config.QueueflowProperties;
import com.queueflow.conversation.ConversationEngine;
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

    /** Meta's one-time webhook URL verification handshake. */
    @GetMapping
    public ResponseEntity<String> verify(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge) {

        if ("subscribe".equals(mode) && properties.whatsapp().verifyToken().equals(verifyToken)) {
            return ResponseEntity.ok(challenge);
        }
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
            InboundMessage.fromPayload(payload).forEach(conversationEngine::handleInbound);
        } catch (Exception e) {
            log.error("Failed to process inbound WhatsApp webhook payload", e);
        }

        // Meta requires a fast 200 regardless of downstream processing outcome, or it will retry/disable the webhook.
        return ResponseEntity.ok().build();
    }
}
