package com.queueflow.auth;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorService;
import com.queueflow.tenant.Tenant;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Onboards a new clinic: creates its Tenant row and its first doctor account together,
 * since in practice "sign up a clinic" and "give someone a way to log in" are the same
 * conversation. There's no platform-admin user table yet - this is guarded by a shared
 * secret header instead of a login, which is fine for you running it yourself and not
 * fine for anything beyond that (see PHASES.md Phase 2).
 */
@RestController
@RequestMapping("/api/platform/tenants")
@RequiredArgsConstructor
public class PlatformAdminController {

    private final QueueflowProperties properties;
    private final TenantService tenantService;
    private final DoctorService doctorService;

    public record OnboardTenantRequest(
            String tenantName,
            String whatsappPhoneNumberId,
            String whatsappAccessToken,
            String localeDefault,
            String firstDoctorName,
            String firstDoctorDepartment,
            String firstDoctorPhoneNumber,
            String firstDoctorPassword
    ) {}

    public record OnboardTenantResponse(Long tenantId, Long doctorId) {}

    @PostMapping
    public ResponseEntity<?> onboardTenant(
            @RequestHeader("X-Platform-Admin-Secret") String providedSecret,
            @RequestBody OnboardTenantRequest request) {

        if (!properties.platform().adminSecret().equals(providedSecret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        Tenant tenant = tenantService.createTenant(
                request.tenantName(), request.whatsappPhoneNumberId(), request.whatsappAccessToken(), request.localeDefault());

        TenantContext.setTenantId(tenant.getId());
        try {
            Doctor doctor = doctorService.createDoctor(
                    request.firstDoctorName(), request.firstDoctorDepartment(),
                    request.firstDoctorPhoneNumber(), request.firstDoctorPassword());
            return ResponseEntity.ok(new OnboardTenantResponse(tenant.getId(), doctor.getId()));
        } finally {
            TenantContext.clear();
        }
    }

    @GetMapping
    public ResponseEntity<List<Tenant>> list(@RequestHeader("X-Platform-Admin-Secret") String providedSecret) {
        if (!properties.platform().adminSecret().equals(providedSecret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(tenantService.listAllTenants());
    }
}
