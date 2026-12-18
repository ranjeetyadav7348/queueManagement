package com.queueflow.doctor;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Doctor/availability management, scoped to the authenticated caller's tenant via
 * row-level security. A clinic's first doctor is created by {@code PlatformAdminController}
 * during onboarding; POST here is for an already-authenticated doctor adding a colleague
 * in their own clinic - tenant_id always comes from the caller's JWT, never from the
 * request body, so no one can create a doctor in a tenant they don't belong to.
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

    public record ConsultFeeRequest(Long feePaise) {}

    /** Null/zero feePaise turns fee collection off for this doctor. */
    @PatchMapping("/{doctorId}/consult-fee")
    public ResponseEntity<Doctor> setConsultFee(@PathVariable Long doctorId, @RequestBody ConsultFeeRequest request) {
        return ResponseEntity.ok(doctorService.setConsultFee(doctorId, request.feePaise()));
    }
}
