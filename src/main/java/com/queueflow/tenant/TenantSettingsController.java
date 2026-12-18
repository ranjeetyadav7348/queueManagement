package com.queueflow.tenant;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * A clinic managing its own settings (today: just its UPI id) rather than going through
 * the platform-admin secret header for something this routine. Scoped to the caller's own
 * tenant via {@link TenantContext} - there's no tenantId in the request, so a doctor can
 * never touch another clinic's settings by guessing an id.
 */
@RestController
@RequestMapping("/api/tenant")
@RequiredArgsConstructor
public class TenantSettingsController {

    private final TenantService tenantService;

    public record UpiVpaRequest(String upiVpa) {}

    @GetMapping
    public Tenant current() {
        return tenantService.getTenant(TenantContext.getTenantId());
    }

    @PatchMapping("/upi-vpa")
    public Tenant setUpiVpa(@RequestBody UpiVpaRequest request) {
        return tenantService.updateUpiVpa(TenantContext.getTenantId(), request.upiVpa());
    }
}
