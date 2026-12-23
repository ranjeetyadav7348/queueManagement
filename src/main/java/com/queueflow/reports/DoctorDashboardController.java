package com.queueflow.reports;

import com.queueflow.doctor.Doctor;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Per-doctor dashboard API; scoped to the logged-in doctor (JWT). */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DoctorDashboardController {

    private final DoctorDashboardService service;

    @GetMapping
    public DoctorDashboardService.Dashboard dashboard(@AuthenticationPrincipal Doctor doctor,
                                                      @RequestParam(required = false) LocalDate date) {
        return service.build(doctor, date);
    }
}
