package com.queueflow.tenant;

import com.queueflow.config.QueueflowProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenantRepository;
    private final QueueflowProperties properties;

    public record WhatsAppCredentials(String phoneNumberId, String accessToken) {}

    @Transactional
    public Tenant createTenant(String name, String whatsappPhoneNumberId, String whatsappAccessToken, String localeDefault) {
        return tenantRepository.save(new Tenant(name, whatsappPhoneNumberId, whatsappAccessToken, localeDefault));
    }

    public List<Tenant> listAllTenants() {
        return tenantRepository.findAll();
    }

    public List<Long> listActiveTenantIds() {
        return tenantRepository.findByActiveTrue().stream().map(Tenant::getId).toList();
    }

    public Tenant getTenant(Long tenantId) {
        return tenantRepository.findById(tenantId)
                .orElseThrow(() -> new IllegalStateException("Tenant not found: " + tenantId));
    }

    @Transactional
    public Tenant updateUpiVpa(Long tenantId, String upiVpa) {
        Tenant tenant = getTenant(tenantId);
        tenant.setUpiVpa(upiVpa);
        return tenantRepository.save(tenant);
    }

    /** Falls back to the platform-wide default (application.yml) when a tenant hasn't set its own token/number yet. */
    public WhatsAppCredentials resolveWhatsAppCredentials(Long tenantId) {
        if (tenantId == null) {
            return new WhatsAppCredentials(properties.whatsapp().phoneNumberId(), properties.whatsapp().accessToken());
        }
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new IllegalStateException("Tenant not found: " + tenantId));
        String phoneNumberId = tenant.getWhatsappPhoneNumberId() != null
                ? tenant.getWhatsappPhoneNumberId() : properties.whatsapp().phoneNumberId();
        String accessToken = tenant.getWhatsappAccessToken() != null
                ? tenant.getWhatsappAccessToken() : properties.whatsapp().accessToken();
        return new WhatsAppCredentials(phoneNumberId, accessToken);
    }
}
