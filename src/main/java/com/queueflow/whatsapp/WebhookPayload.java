package com.queueflow.whatsapp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Subset of Meta's WhatsApp Cloud API webhook payload shape - only what we actually read. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WebhookPayload(String object, List<Entry> entry) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(String id, List<Change> changes) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Change(Value value, String field) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Value(Metadata metadata, List<Message> messages) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Metadata(String phone_number_id) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(String from, String id, String type, Text text, Interactive interactive) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Text(String body) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Interactive(String type, Reply button_reply, Reply list_reply) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Reply(String id, String title) {}
}
