package com.queueflow.auth;

import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final DoctorRepository doctorRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public record LoginRequest(String phoneNumber, String password) {}
    public record LoginResponse(String token, Long doctorId, Long tenantId, String name) {}

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        // A doctor's tenant isn't known until after this lookup, so it has to run with the
        // narrow cross-tenant bypass rather than a tenant context we don't have yet.
        Doctor doctor = TenantContext.runWithBypass(() ->
                doctorRepository.findByPhoneNumber(request.phoneNumber())
                        .filter(d -> d.getPasswordHash() != null && passwordEncoder.matches(request.password(), d.getPasswordHash()))
                        .orElse(null));

        if (doctor == null) {
            return ResponseEntity.status(401).build();
        }
        String token = jwtService.issueToken(doctor.getId(), doctor.getTenantId(), "DOCTOR");
        return ResponseEntity.ok(new LoginResponse(token, doctor.getId(), doctor.getTenantId(), doctor.getName()));
    }
}
