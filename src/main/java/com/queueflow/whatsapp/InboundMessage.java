package com.queueflow.whatsapp;

import java.util.List;
import java.util.Optional;

/** Normalized inbound message handed to the conversation engine, independent of Meta's wire format. */
public record InboundMessage(String fromPhoneNumber, String text, String replyId) {

    public static List<InboundMessage> fromPayload(WebhookPayload payload) {
        if (payload.entry() == null) return List.of();
        return payload.entry().stream()
                .filter(e -> e.changes() != null)
                .flatMap(e -> e.changes().stream())
                .map(WebhookPayload.Change::value)
                .filter(v -> v != null && v.messages() != null)
                .flatMap(v -> v.messages().stream())
                .map(InboundMessage::fromWire)
                .toList();
    }

    private static InboundMessage fromWire(WebhookPayload.Message m) {
        String replyId = Optional.ofNullable(m.interactive())
                .map(i -> i.button_reply() != null ? i.button_reply() : i.list_reply())
                .map(WebhookPayload.Reply::id)
                .orElse(null);
        String text = m.text() != null ? m.text().body() : null;
        return new InboundMessage(m.from(), text, replyId);
    }

    /** The reply id if this was a button/list tap, otherwise the free-text body trimmed. */
    public String effectiveInput() {
        return replyId != null ? replyId : (text != null ? text.trim() : "");
    }
}
