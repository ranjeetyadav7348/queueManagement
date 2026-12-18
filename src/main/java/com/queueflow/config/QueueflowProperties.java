package com.queueflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "queueflow")
public record QueueflowProperties(
        WhatsApp whatsapp,
        Queue queue,
        Jwt jwt,
        Platform platform
) {
    public record WhatsApp(
            String verifyToken,
            String accessToken,
            String phoneNumberId,
            String graphApiVersion,
            String graphApiBaseUrl,
            String appSecret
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
