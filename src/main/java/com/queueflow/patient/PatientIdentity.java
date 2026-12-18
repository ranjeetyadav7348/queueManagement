package com.queueflow.patient;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Platform-wide (no RLS) record of which tenants a phone number has been seen at - the
 * narrow, privacy-conscious slice of "multi-branch patient history" that doesn't require
 * breaking Phase 2's tenant isolation guarantee. See V5__patient_identity.sql.
 */
@Entity
@Table(name = "patient_identity")
@Getter
@Setter
@NoArgsConstructor
public class PatientIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "first_seen_at", nullable = false, updatable = false)
    private Instant firstSeenAt = Instant.now();

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt = Instant.now();

    public PatientIdentity(String phoneNumber, Long tenantId) {
        this.phoneNumber = phoneNumber;
        this.tenantId = tenantId;
    }
}
