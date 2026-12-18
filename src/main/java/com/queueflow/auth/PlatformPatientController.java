package com.queueflow.auth;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.patient.PatientIdentity;
import com.queueflow.patient.PatientIdentityRepository;
import com.queueflow.tenant.Tenant;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Answers "has this phone number used QueueFlow before, anywhere?" for the platform
 * operator - the narrow, privacy-conscious slice of multi-branch patient history that
 * doesn't require breaking Phase 2's tenant isolation (see PatientIdentity /
 * V5__patient_identity.sql). Deliberately returns only which tenants and when, never any
 * clinic's actual patient/visit data - a clinic still can't see another's records through
 * this, only the platform operator can see the cross-tenant shape.
 */
@RestController
@RequestMapping("/api/platform/patients")
@RequiredArgsConstructor
public class PlatformPatientController {

    private final QueueflowProperties properties;
    private final PatientIdentityRepository patientIdentityRepository;
    private final TenantService tenantService;

    public record TenantSighting(Long tenantId, String tenantName, java.time.Instant firstSeenAt, java.time.Instant lastSeenAt) {}

    @GetMapping("/{phoneNumber}")
    public ResponseEntity<List<TenantSighting>> lookup(
            @RequestHeader("X-Platform-Admin-Secret") String providedSecret,
            @PathVariable String phoneNumber) {

        if (!properties.platform().adminSecret().equals(providedSecret)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        List<TenantSighting> sightings = patientIdentityRepository.findByPhoneNumber(phoneNumber).stream()
                .map(this::toSighting)
                .toList();
        return ResponseEntity.ok(sightings);
    }

    private TenantSighting toSighting(PatientIdentity identity) {
        Tenant tenant = tenantService.getTenant(identity.getTenantId());
        return new TenantSighting(tenant.getId(), tenant.getName(), identity.getFirstSeenAt(), identity.getLastSeenAt());
    }
}
