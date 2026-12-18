package com.queueflow.doctor;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Doctor/availability management. The create-doctor endpoint is intentionally open in
 * Phase 1 (single-tenant bootstrap, no admin console yet) - PHASES.md Phase 2 replaces
 * it with a real platform-admin onboarding flow and this must be locked down before then.
 */
@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService doctorService;

    public record CreateDoctorRequest(String name, String department, String phoneNumber, String password) {}
    public record AvailabilityRequest(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, Short slotMinutes) {}

    @PostMapping
    public ResponseEntity<Doctor> create(@RequestBody CreateDoctorRequest request) {
        Doctor doctor = doctorService.createDoctor(request.name(), request.department(), request.phoneNumber(), request.password());
        return ResponseEntity.ok(doctor);
    }

    @GetMapping
    public List<Doctor> list() {
        return doctorService.listActiveDoctors();
    }

    @PostMapping("/{doctorId}/availability")
    public ResponseEntity<DoctorAvailability> setAvailability(@PathVariable Long doctorId, @RequestBody AvailabilityRequest request) {
        short slotMinutes = request.slotMinutes() != null ? request.slotMinutes() : 10;
        DoctorAvailability availability = doctorService.setAvailability(
                doctorId, request.dayOfWeek(), request.startTime(), request.endTime(), slotMinutes);
        return ResponseEntity.ok(availability);
    }

    @GetMapping("/{doctorId}/availability")
    public List<DoctorAvailability> getAvailability(@PathVariable Long doctorId) {
        return doctorService.getAvailability(doctorId);
    }
}
