package com.queueflow.doctor;

import com.queueflow.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * Creates a doctor under the <em>current</em> tenant context - never a tenant id taken
     * from caller input, so one tenant's admin can never create a doctor in another
     * tenant's clinic. Called either by PlatformAdminController (context = the tenant it
     * just created) or by an already-authenticated doctor adding a colleague.
     */
    @Transactional
    public Doctor createDoctor(String name, String department, String phoneNumber, String rawPassword) {
        Doctor doctor = new Doctor(name, department);
        doctor.setTenantId(TenantContext.getTenantId());
        doctor.setPhoneNumber(phoneNumber);
        if (rawPassword != null && !rawPassword.isBlank()) {
            doctor.setPasswordHash(passwordEncoder.encode(rawPassword));
        }
        return doctorRepository.save(doctor);
    }

    public List<Doctor> listActiveDoctors() {
        return doctorRepository.findByActiveTrue();
    }

    public Doctor getDoctor(Long doctorId) {
        return doctorRepository.findById(doctorId)
                .orElseThrow(() -> new IllegalArgumentException("Doctor not found: " + doctorId));
    }

    @Transactional
    public DoctorAvailability setAvailability(Long doctorId, DayOfWeek dayOfWeek, LocalTime start, LocalTime end, short slotMinutes) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end_time must be after start_time");
        }
        DoctorAvailability availability = new DoctorAvailability(doctorId, dayOfWeek, start, end, slotMinutes);
        availability.setTenantId(TenantContext.getTenantId());
        return availabilityRepository.save(availability);
    }

    public List<DoctorAvailability> getAvailability(Long doctorId) {
        return availabilityRepository.findByDoctorIdAndActiveTrue(doctorId);
    }

    /** Null or zero disables fee collection for this doctor - new bookings skip the UPI-link step entirely. */
    @Transactional
    public Doctor setConsultFee(Long doctorId, Long feePaise) {
        Doctor doctor = getDoctor(doctorId);
        doctor.setConsultFeePaise(feePaise);
        return doctorRepository.save(doctor);
    }
}
