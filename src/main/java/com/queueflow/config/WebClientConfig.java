package com.queueflow.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient whatsAppWebClient(QueueflowProperties properties) {
        return WebClient.builder()
                .baseUrl(properties.whatsapp().graphApiBaseUrl())
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Bean
    public WebClient twilioWebClient(QueueflowProperties properties) {
        return WebClient.builder()
                .baseUrl(properties.twilio().apiBaseUrl())
                .build();
    }
}
