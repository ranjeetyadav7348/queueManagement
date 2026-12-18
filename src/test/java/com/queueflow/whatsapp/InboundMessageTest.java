package com.queueflow.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class InboundMessageTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesFreeTextMessageWithPhoneNumberId() throws Exception {
        String json = """
            {
              "object": "whatsapp_business_account",
              "entry": [{
                "id": "1",
                "changes": [{
                  "field": "messages",
                  "value": {
                    "metadata": {"phone_number_id": "1234567890"},
                    "messages": [{"from": "919999999999", "id": "wamid.1", "type": "text", "text": {"body": "Hello"}}]
                  }
                }]
              }]
            }
            """;
        WebhookPayload payload = objectMapper.readValue(json, WebhookPayload.class);
        List<InboundMessage.ValueGroup> groups = InboundMessage.groupsFromPayload(payload);

        assertEquals(1, groups.size());
        assertEquals("1234567890", groups.get(0).phoneNumberId());
        assertEquals(1, groups.get(0).messages().size());
        assertEquals("919999999999", groups.get(0).messages().get(0).fromPhoneNumber());
        assertEquals("Hello", groups.get(0).messages().get(0).effectiveInput());
        assertNull(groups.get(0).messages().get(0).replyId());
    }

    @Test
    void parsesInteractiveButtonReply() throws Exception {
        String json = """
            {
              "object": "whatsapp_business_account",
              "entry": [{
                "id": "1",
                "changes": [{
                  "field": "messages",
                  "value": {
                    "metadata": {"phone_number_id": "1234567890"},
                    "messages": [{
                      "from": "919999999999", "id": "wamid.2", "type": "interactive",
                      "interactive": {"type": "button_reply", "button_reply": {"id": "lang:en", "title": "English"}}
                    }]
                  }
                }]
              }]
            }
            """;
        WebhookPayload payload = objectMapper.readValue(json, WebhookPayload.class);
        List<InboundMessage.ValueGroup> groups = InboundMessage.groupsFromPayload(payload);

        assertEquals("lang:en", groups.get(0).messages().get(0).effectiveInput());
    }

    @Test
    void returnsEmptyListWhenNoMessagesPresent() throws Exception {
        String json = """
            {"object": "whatsapp_business_account", "entry": [{"id": "1", "changes": [{"field": "messages", "value": {}}]}]}
            """;
        WebhookPayload payload = objectMapper.readValue(json, WebhookPayload.class);
        assertEquals(0, InboundMessage.groupsFromPayload(payload).size());
    }
}
