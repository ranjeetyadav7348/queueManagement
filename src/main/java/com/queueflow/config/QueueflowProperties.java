package com.queueflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "queueflow")
public record QueueflowProperties(
        WhatsApp whatsapp,
        Queue queue,
        Jwt jwt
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
}
