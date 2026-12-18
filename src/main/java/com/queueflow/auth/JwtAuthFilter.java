package com.queueflow.auth;

import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.tenant.TenantContext;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Also sets {@link TenantContext} for the request's duration from the JWT's tenantId
 * claim - this is what makes every downstream repository call (and WhatsApp send) land in
 * the right clinic's data without threading a tenant id through method signatures. The
 * finally block is load-bearing: Tomcat reuses worker threads across requests, so leaving
 * this set would leak one request's tenant into the next unrelated one.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final DoctorRepository doctorRepository;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        Long tenantIdFromToken = null;

        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.parse(header.substring("Bearer ".length()));
                Long doctorId = Long.valueOf(claims.getSubject());
                String role = claims.get("role", String.class);
                tenantIdFromToken = claims.get("tenantId", Long.class);
                TenantContext.setTenantId(tenantIdFromToken);

                java.util.Optional<Doctor> doctor = doctorRepository.findById(doctorId);
                if (doctor.isPresent() && SecurityContextHolder.getContext().getAuthentication() == null) {
                    var authToken = new UsernamePasswordAuthenticationToken(
                            doctor.get(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            } catch (JwtException | IllegalArgumentException ignored) {
                // leave unauthenticated; the downstream authorization rule will reject it with 401/403
            }
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
