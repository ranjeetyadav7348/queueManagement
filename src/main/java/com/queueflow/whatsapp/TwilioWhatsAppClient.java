package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.tenant.Tenant;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Twilio's WhatsApp API, used instead of Meta's Cloud API while a clinic's business display
 * name is stuck in Meta's review queue (Twilio has no equivalent gate). Switched in via
 * {@code queueflow.messaging.provider=twilio} (QueueflowProperties) - the default, since
 * that review can take a day or more and this is meant to unblock testing in the meantime.
 *
 * Twilio has no native equivalent of Meta's interactive buttons/lists outside its separately
 * provisioned Content API templates, so those degrade here to a numbered plain-text list -
 * good enough to keep the booking conversation usable, but replies come back as free text
 * ("2") rather than a button-tap id, which {@link InboundMessage#effectiveInput()} already
 * handles since it falls back to trimmed text when there's no replyId.
 *
 * sendTemplateMessage (the T-30/T-20 reminders) similarly has no simple body-param
 * equivalent on Twilio outside Content API templates, so it degrades to a plain-text
 * send - fine inside the 24h session window, but Twilio will reject it the same way Meta
 * would reject an unapproved template send outside that window. Wiring up a real Twilio
 * Content Template is future work if reminders need to go out over this channel too.
 */
@Component
@ConditionalOnProperty(prefix = "queueflow.messaging", name = "provider", havingValue = "twilio", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class TwilioWhatsAppClient implements WhatsAppClient {

    private final WebClient twilioWebClient;
    private final QueueflowProperties properties;
    private final TenantService tenantService;

    @Override
    public void sendText(String toPhoneNumber, String body) {
        send(resolveFrom(TenantContext.getTenantId()), toPhoneNumber, body);
    }

    @Override
    public void sendInteractiveButtons(String toPhoneNumber, String bodyText, List<Button> buttons) {
        send(resolveFrom(TenantContext.getTenantId()), toPhoneNumber, asNumberedText(bodyText, buttons.stream().map(Button::title).toList()));
    }

    @Override
    public void sendInteractiveList(String toPhoneNumber, String bodyText, String buttonLabel, List<ListRow> rows) {
        send(resolveFrom(TenantContext.getTenantId()), toPhoneNumber, asNumberedText(bodyText, rows.stream().map(ListRow::title).toList()));
    }

    @Override
    public void sendDocument(String toPhoneNumber, String documentUrl, String caption, String filename) {
        String from = resolveFrom(TenantContext.getTenantId());
        MultiValueMap<String, String> form = baseForm(from, toPhoneNumber);
        form.add("Body", caption == null ? "" : caption);
        form.add("MediaUrl", documentUrl);
        post(form);
    }

    @Override
    public void sendTemplateMessage(Long tenantId, String toPhoneNumber, String templateName, String languageCode, List<String> bodyParams) {
        log.warn("Sending template '{}' as plain text over Twilio - no Content Template is configured for it yet, " +
                "so this only works inside the 24h session window.", templateName);
        send(resolveFrom(tenantId), toPhoneNumber, String.join(" | ", bodyParams));
    }

    private String asNumberedText(String bodyText, List<String> optionLabels) {
        String options = IntStream.range(0, optionLabels.size())
                .mapToObj(i -> (i + 1) + ". " + optionLabels.get(i))
                .collect(Collectors.joining("\n"));
        return bodyText + "\n\n" + options + "\n\n(Reply with the number of your choice)";
    }

    private String resolveFrom(Long tenantId) {
        if (tenantId != null) {
            Tenant tenant = tenantService.getTenant(tenantId);
            if (tenant.getWhatsappPhoneNumberId() != null) {
                return tenant.getWhatsappPhoneNumberId();
            }
        }
        return properties.twilio().whatsappFrom();
    }

    private void send(String from, String toPhoneNumber, String body) {
        MultiValueMap<String, String> form = baseForm(from, toPhoneNumber);
        form.add("Body", body);
        post(form);
    }

    private MultiValueMap<String, String> baseForm(String from, String toPhoneNumber) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("From", from);
        form.add("To", "whatsapp:" + toPhoneNumber);
        return form;
    }

    private void post(MultiValueMap<String, String> form) {
        String accountSid = properties.twilio().accountSid();
        String path = "/2010-04-01/Accounts/%s/Messages.json".formatted(accountSid);
        twilioWebClient.post()
                .uri(path)
                .header(HttpHeaders.AUTHORIZATION, basicAuth(accountSid, properties.twilio().authToken()))
                .body(BodyInserters.fromFormData(form))
                .retrieve()
                .toBodilessEntity()
                .then()
                .subscribe(
                        v -> {},
                        error -> {
                            String detail = error instanceof WebClientResponseException wcre
                                    ? wcre.getResponseBodyAsString()
                                    : error.getMessage();
                            log.error("Twilio send failed: {}", detail);
                        }
                );
    }

    private String basicAuth(String accountSid, String authToken) {
        String credentials = accountSid + ":" + authToken;
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }
}
