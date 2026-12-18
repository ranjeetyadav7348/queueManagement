package com.queueflow.auth;

import com.queueflow.config.QueueflowProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

@Service
@RequiredArgsConstructor
public class JwtService {

    private final QueueflowProperties properties;

    private SecretKey key() {
        return Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public String issueToken(Long doctorId, Long tenantId, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(doctorId))
                .claim("tenantId", tenantId)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.jwt().expiryMinutes(), ChronoUnit.MINUTES)))
                .signWith(key())
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key()).build().parseSignedClaims(token).getPayload();
    }
}
