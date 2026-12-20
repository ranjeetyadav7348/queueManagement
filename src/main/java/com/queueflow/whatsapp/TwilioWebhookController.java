package com.queueflow.whatsapp;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Twilio's WhatsApp webhook. Receives traffic whenever queueflow.messaging.provider=twilio
 * (the default) - see TwilioWhatsAppClient for the send side and QueueflowProperties for the
 * switch. Twilio posts application/x-www-form-urlencoded, not JSON like Meta, and signs with
 * a different scheme (X-Twilio-Signature, see TwilioSignatureVerifier) - hence a separate
 * endpoint and verifier rather than branching inside the Meta controller.
 */
@RestController
@RequestMapping("/webhook/twilio")
@RequiredArgsConstructor
@Slf4j
public class TwilioWebhookController {

    private final TwilioSignatureVerifier signatureVerifier;
    private final InboundMessageRouter router;

    @PostMapping(consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> receive(
            @org.springframework.web.bind.annotation.RequestParam MultiValueMap<String, String> formParams,
            @RequestHeader(value = "X-Twilio-Signature", required = false) String signature) {

        if (!signatureVerifier.isValid(formParams, signature)) {
            log.warn("Rejected Twilio webhook delivery with invalid signature");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            String from = firstValue(formParams, "From");
            String to = firstValue(formParams, "To");
            String body = firstValue(formParams, "Body");
            log.info("Twilio webhook delivery received from {} to {}", from, to);
            router.route(to, List.of(new InboundMessage(stripWhatsappPrefix(from), body, null)));
        } catch (Exception e) {
            log.error("Failed to process inbound Twilio webhook payload", e);
        }

        // Twilio retries on non-2xx, same as Meta - always ack fast regardless of downstream outcome.
        return ResponseEntity.ok().build();
    }

    private String firstValue(MultiValueMap<String, String> formParams, String key) {
        List<String> values = formParams.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    /** Twilio prefixes WhatsApp numbers with "whatsapp:" (e.g. "whatsapp:+9199..."); the rest
     *  of the app deals in bare phone numbers, same shape Meta's webhook already hands over. */
    private String stripWhatsappPrefix(String phoneNumber) {
        if (phoneNumber == null) return null;
        return phoneNumber.startsWith("whatsapp:") ? phoneNumber.substring("whatsapp:".length()) : phoneNumber;
    }
}
