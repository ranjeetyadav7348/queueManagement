package com.queueflow.patient;

import com.queueflow.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Returning patients are recognized by phone number and their stored profile is reused
 * (one-tap confirm in the WhatsApp flow) rather than re-collected every visit.
 */
@Service
@RequiredArgsConstructor
public class PatientService {

    private final PatientRepository patientRepository;

    public Optional<Patient> findByPhone(String phoneNumber) {
        return patientRepository.findByPhoneNumber(phoneNumber);
    }

    @Transactional
    public Patient upsert(String phoneNumber, String name, short age, String sex, String preferredLanguage) {
        Patient patient = patientRepository.findByPhoneNumber(phoneNumber)
                .orElseGet(() -> {
                    Patient fresh = new Patient(phoneNumber, name, age, sex, preferredLanguage);
                    fresh.setTenantId(TenantContext.getTenantId());
                    return fresh;
                });
        patient.setName(name);
        patient.setAge(age);
        patient.setSex(sex);
        patient.setPreferredLanguage(preferredLanguage);
        patient.setUpdatedAt(Instant.now());
        return patientRepository.save(patient);
    }

    @Transactional
    public Patient updateLanguage(Patient patient, String language) {
        patient.setPreferredLanguage(language);
        patient.setUpdatedAt(Instant.now());
        return patientRepository.save(patient);
    }
}
