package com.queueflow.patient;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "patient")
@Getter
@Setter
@NoArgsConstructor
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "phone_number", nullable = false, length = 20)
    private String phoneNumber;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private short age;

    @Column(nullable = false, length = 20)
    private String sex;

    @Column(name = "preferred_language", nullable = false, length = 10)
    private String preferredLanguage = "en";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Patient(String phoneNumber, String name, short age, String sex, String preferredLanguage) {
        this.phoneNumber = phoneNumber;
        this.name = name;
        this.age = age;
        this.sex = sex;
        this.preferredLanguage = preferredLanguage;
    }
}
