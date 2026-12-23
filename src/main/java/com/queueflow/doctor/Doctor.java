package com.queueflow.doctor;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "doctor")
@Getter
@Setter
@NoArgsConstructor
public class Doctor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 120)
    private String department;

    @Column(name = "phone_number", length = 20, unique = true)
    private String phoneNumber;

    @JsonIgnore // a bcrypt hash has no business leaving the server - GET /api/doctors serializes this entity directly
    @Column(name = "password_hash")
    private String passwordHash;

    /** Null/zero means no fee is collected for this doctor - the UPI-link flow is skipped entirely. */
    @Column(name = "consult_fee_paise")
    private Long consultFeePaise;

    @Column(nullable = false)
    private boolean active = true;

    /** Admins get the all-doctors report menu on WhatsApp instead of just their own. */
    @Column(nullable = false)
    private boolean admin = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Doctor(String name, String department) {
        this.name = name;
        this.department = department;
    }
}
