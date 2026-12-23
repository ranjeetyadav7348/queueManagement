package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Direct Meta WhatsApp Cloud API implementation. Session messages (free text / interactive)
 * only work within the 24h customer-service window; anything proactive - the T-30/T-20
 * reminders - MUST go through {@link #sendTemplateMessage} with a template Meta has already
 * approved (see PRD §9).
 *
 * Each clinic has its own WhatsApp number (PRD §11 decision), so every send resolves the
 * phone number id / access token to use from whichever tenant is current in
 * {@link TenantContext} - callers don't pass credentials themselves, the same way they
 * don't thread tenant_id through repository queries (row-level security handles that side).
 *
 * All sends are fire-and-forget from the caller's perspective: this subscribes internally
 * rather than returning the Mono, because a Mono nobody subscribes to never actually runs
 * - returning it here invited exactly that bug once (ConversationEngine never subscribed,
 * so no message was ever sent). There's nothing for a caller to compose with a reactive
 * chain here anyway.
 */
@Component
@ConditionalOnProperty(prefix = "queueflow.messaging", name = "provider", havingValue = "meta", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class MetaWhatsAppClient implements WhatsAppClient {

    private static final int MAX_LIST_ROWS = 10;

    private final WebClient whatsAppWebClient;
    private final QueueflowProperties properties;
    private final TenantService tenantService;

    @Override
    public void sendText(String toPhoneNumber, String body) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "text");
        payload.put("text", Map.of("body", body));
        post(payload);
    }

    @Override
    public void sendInteractiveButtons(String toPhoneNumber, String bodyText, List<Button> buttons) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "interactive");
        payload.put("interactive", Map.of(
                "type", "button",
                "body", Map.of("text", bodyText),
                "action", Map.of("buttons", buttons.stream().map(Button::toWireFormat).toList())
        ));
        post(payload);
    }

    @Override
    public void sendInteractiveList(String toPhoneNumber, String bodyText, String buttonLabel, List<ListRow> allRows) {
        // Meta rejects interactive lists with more than 10 rows total (error 131009).
        List<ListRow> rows = allRows.size() > MAX_LIST_ROWS ? allRows.subList(0, MAX_LIST_ROWS) : allRows;
        if (rows.size() < allRows.size()) {
            log.warn("Interactive list truncated from {} to {} rows (WhatsApp limit)", allRows.size(), rows.size());
        }
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "interactive");
        payload.put("interactive", Map.of(
                "type", "list",
                "body", Map.of("text", bodyText),
                "action", Map.of(
                        "button", buttonLabel,
                        "sections", List.of(Map.of(
                                "title", "Options",
                                "rows", rows.stream().map(ListRow::toWireFormat).toList()
                        ))
                )
        ));
        post(payload);
    }

    /**
     * Post-visit delivery: prescription photo/PDF straight to the same thread the patient
     * already booked through. documentUrl must be publicly fetchable - Meta's servers
     * download it, there's no file upload endpoint on our side (PRD §6, Phase 3).
     */
    @Override
    public void sendDocument(String toPhoneNumber, String documentUrl, String caption, String filename) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "document");
        payload.put("document", Map.of("link", documentUrl, "caption", caption, "filename", filename));
        post(payload);
    }

    /**
     * Proactive, outside-session-window send. templateName must already be Meta-approved.
     * Takes an explicit tenantId (rather than reading TenantContext) because the reminder
     * engine runs from a background scheduler/event listener where the context is still
     * the triggering request's - passing it explicitly keeps that dependency visible.
     */
    @Override
    public void sendTemplateMessage(Long tenantId, String toPhoneNumber, String templateName, String languageCode, List<String> bodyParams) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "template");
        Map<String, Object> template = new LinkedHashMap<>();
        template.put("name", templateName);
        template.put("language", Map.of("code", languageCode));
        if (!bodyParams.isEmpty()) {
            template.put("components", List.of(Map.of(
                    "type", "body",
                    "parameters", bodyParams.stream().map(p -> Map.of("type", "text", "text", p)).toList()
            )));
        }
        payload.put("template", template);
        post(tenantService.resolveWhatsAppCredentials(tenantId), payload);
    }

    private Map<String, Object> baseMessage(String toPhoneNumber) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", toPhoneNumber);
        return payload;
    }

    private void post(Map<String, Object> payload) {
        post(tenantService.resolveWhatsAppCredentials(TenantContext.getTenantId()), payload);
    }

    private void post(TenantService.WhatsAppCredentials credentials, Map<String, Object> payload) {
        String path = "/%s/%s/messages".formatted(properties.whatsapp().graphApiVersion(), credentials.phoneNumberId());
        send(path, credentials, payload).subscribe(
                v -> {},
                error -> {
                    String detail = error instanceof WebClientResponseException wcre
                            ? wcre.getResponseBodyAsString()
                            : error.getMessage();
                    log.error("WhatsApp send failed: {}", detail);
                }
        );
    }

    private Mono<Void> send(String path, TenantService.WhatsAppCredentials credentials, Map<String, Object> payload) {
        return whatsAppWebClient.post()
                .uri(path)
                .header("Authorization", "Bearer " + credentials.accessToken())
                .bodyValue(payload)
                .retrieve()
                .toBodilessEntity()
                .then();
    }
}
