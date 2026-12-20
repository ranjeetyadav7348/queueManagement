package com.queueflow.whatsapp;

import java.util.List;
import java.util.Map;

/**
 * Provider-agnostic boundary for sending outbound WhatsApp messages. Two implementations
 * exist - {@link MetaWhatsAppClient} (direct Meta Cloud API) and {@link TwilioWhatsAppClient}
 * (Twilio's WhatsApp API) - selected at startup via {@code queueflow.messaging.provider}
 * (see QueueflowProperties). Only one is ever active; callers never know which.
 */
public interface WhatsAppClient {

    void sendText(String toPhoneNumber, String body);

    void sendInteractiveButtons(String toPhoneNumber, String bodyText, List<Button> buttons);

    void sendInteractiveList(String toPhoneNumber, String bodyText, String buttonLabel, List<ListRow> rows);

    void sendDocument(String toPhoneNumber, String documentUrl, String caption, String filename);

    void sendTemplateMessage(Long tenantId, String toPhoneNumber, String templateName, String languageCode, List<String> bodyParams);

    record Button(String id, String title) {
        Map<String, Object> toWireFormat() {
            return Map.of("type", "reply", "reply", Map.of("id", id, "title", title));
        }
    }

    record ListRow(String id, String title, String description) {
        Map<String, Object> toWireFormat() {
            return Map.of("id", id, "title", title, "description", description == null ? "" : description);
        }
    }
}
