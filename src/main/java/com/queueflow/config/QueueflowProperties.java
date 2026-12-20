package com.queueflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "queueflow")
public record QueueflowProperties(
        Messaging messaging,
        WhatsApp whatsapp,
        Twilio twilio,
        Queue queue,
        Jwt jwt,
        Platform platform
) {
    /** Which outbound/inbound channel is active: "twilio" (default, for testing while Meta's
     *  display-name review is pending) or "meta" (direct Cloud API, once approved). */
    public record Messaging(
            String provider
    ) {}

    public record WhatsApp(
            String verifyToken,
            String accessToken,
            String phoneNumberId,
            String graphApiVersion,
            String graphApiBaseUrl,
            String appSecret
    ) {}

    /** accountSid/authToken are the platform's own Twilio credentials (not per-tenant, unlike
     *  Meta). whatsappFrom is only a platform-wide fallback - each tenant's own WhatsApp
     *  "from" number lives in Tenant.whatsappPhoneNumberId, same column Meta mode uses for
     *  its phone_number_id (it's just an opaque per-tenant sender identifier either way). */
    public record Twilio(
            String accountSid,
            String authToken,
            String whatsappFrom,
            String apiBaseUrl,
            /** Exact public URL Twilio POSTs the webhook to, e.g.
             *  "https://api.wishmas.site/webhook/twilio" - signature verification needs this
             *  verbatim rather than trusting the request as seen behind Caddy's reverse proxy. */
            String webhookUrl
    ) {}

    public record Queue(
            int defaultSlotMinutes,
            int noShowGraceMinutes,
            List<Integer> reminderThresholdsMinutes
    ) {}

    public record Jwt(
            String secret,
            int expiryMinutes
    ) {}

    /**
     * admin-secret guards /api/platform/** - there's no platform-admin user table yet
     * (Phase 2 MVP), so a shared secret header is the bootstrap mechanism. Replace with
     * real platform-admin accounts before this is anything but you running it yourself.
     */
    public record Platform(
            String adminSecret
    ) {}
}
