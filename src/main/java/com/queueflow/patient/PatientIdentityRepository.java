package com.queueflow.patient;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PatientIdentityRepository extends JpaRepository<PatientIdentity, Long> {
    List<PatientIdentity> findByPhoneNumber(String phoneNumber);
    Optional<PatientIdentity> findByPhoneNumberAndTenantId(String phoneNumber, Long tenantId);
}
