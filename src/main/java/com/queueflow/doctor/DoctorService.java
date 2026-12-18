package com.queueflow.doctor;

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

    @Transactional
    public Doctor createDoctor(String name, String department, String phoneNumber, String rawPassword) {
        Doctor doctor = new Doctor(name, department);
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
        return availabilityRepository.save(availability);
    }

    public List<DoctorAvailability> getAvailability(Long doctorId) {
        return availabilityRepository.findByDoctorIdAndActiveTrue(doctorId);
    }
}
