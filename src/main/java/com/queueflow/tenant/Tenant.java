package com.queueflow.tenant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * One clinic. Deliberately has no row-level security policy of its own - it's
 * platform-admin-managed data, not patient data, and is reached only through
 * {@code PlatformAdminController} rather than through tenant-scoped application queries.
 */
@Entity
@Table(name = "tenant")
@Getter
@Setter
@NoArgsConstructor
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(name = "whatsapp_phone_number_id", nullable = false, unique = true, length = 64)
    private String whatsappPhoneNumberId;

    /** Null falls back to the platform-wide default token in application.yml (useful for local/dev). */
    @JsonIgnore // a Meta access token has no business leaving the server - GET /api/platform/tenants serializes this entity directly
    @Column(name = "whatsapp_access_token", length = 512)
    private String whatsappAccessToken;

    /** The clinic's own UPI id - consult fees collected here go to the clinic, never through the platform. */
    @Column(name = "upi_vpa", length = 100)
    private String upiVpa;

    @Column(name = "locale_default", nullable = false, length = 10)
    private String localeDefault = "en";

    @Column(nullable = false, length = 40)
    private String plan = "trial";

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Tenant(String name, String whatsappPhoneNumberId, String whatsappAccessToken, String localeDefault) {
        this.name = name;
        this.whatsappPhoneNumberId = whatsappPhoneNumberId;
        this.whatsappAccessToken = whatsappAccessToken;
        this.localeDefault = localeDefault != null ? localeDefault : "en";
    }
}
