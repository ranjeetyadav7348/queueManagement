package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thin wrapper over the Meta WhatsApp Cloud API's "send message" endpoint. Session
 * messages (free text / interactive) only work within the 24h customer-service window;
 * anything proactive - the T-30/T-20 reminders - MUST go through {@link #sendTemplateMessage}
 * with a template Meta has already approved (see PRD §9).
 *
 * Each clinic has its own WhatsApp number (PRD §11 decision), so every send resolves the
 * phone number id / access token to use from whichever tenant is current in
 * {@link TenantContext} - callers don't pass credentials themselves, the same way they
 * don't thread tenant_id through repository queries (row-level security handles that side).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WhatsAppClient {

    private final WebClient whatsAppWebClient;
    private final QueueflowProperties properties;
    private final TenantService tenantService;

    public Mono<Void> sendText(String toPhoneNumber, String body) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "text");
        payload.put("text", Map.of("body", body));
        return post(payload);
    }

    public Mono<Void> sendInteractiveButtons(String toPhoneNumber, String bodyText, List<Button> buttons) {
        Map<String, Object> payload = baseMessage(toPhoneNumber);
        payload.put("type", "interactive");
        payload.put("interactive", Map.of(
                "type", "button",
                "body", Map.of("text", bodyText),
                "action", Map.of("buttons", buttons.stream().map(Button::toWireFormat).toList())
        ));
        return post(payload);
    }

    public Mono<Void> sendInteractiveList(String toPhoneNumber, String bodyText, String buttonLabel, List<ListRow> rows) {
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
        return post(payload);
    }

    /**
     * Proactive, outside-session-window send. templateName must already be Meta-approved.
     * Takes an explicit tenantId (rather than reading TenantContext) because the reminder
     * engine runs from a background scheduler/event listener where the context is still
     * the triggering request's - passing it explicitly keeps that dependency visible.
     */
    public Mono<Void> sendTemplateMessage(Long tenantId, String toPhoneNumber, String templateName, String languageCode, List<String> bodyParams) {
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
        return post(tenantService.resolveWhatsAppCredentials(tenantId), payload);
    }

    private Map<String, Object> baseMessage(String toPhoneNumber) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", toPhoneNumber);
        return payload;
    }

    private Mono<Void> post(Map<String, Object> payload) {
        return post(tenantService.resolveWhatsAppCredentials(TenantContext.getTenantId()), payload);
    }

    private Mono<Void> post(TenantService.WhatsAppCredentials credentials, Map<String, Object> payload) {
        String path = "/%s/%s/messages".formatted(properties.whatsapp().graphApiVersion(), credentials.phoneNumberId());
        return whatsAppWebClient.post()
                .uri(path)
                .header("Authorization", "Bearer " + credentials.accessToken())
                .bodyValue(payload)
                .retrieve()
                .toBodilessEntity()
                .doOnError(e -> log.error("WhatsApp send failed: {}", e.getMessage()))
                .then();
    }

    public record Button(String id, String title) {
        Map<String, Object> toWireFormat() {
            return Map.of("type", "reply", "reply", Map.of("id", id, "title", title));
        }
    }

    public record ListRow(String id, String title, String description) {
        Map<String, Object> toWireFormat() {
            return Map.of("id", id, "title", title, "description", description == null ? "" : description);
        }
    }
}
