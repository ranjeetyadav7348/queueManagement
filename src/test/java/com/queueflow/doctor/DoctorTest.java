package com.queueflow.doctor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression test: GET /api/doctors serializes this entity directly, and once did leak
 * the bcrypt passwordHash in the JSON response to any authenticated doctor in the tenant.
 */
class DoctorTest {

    @Test
    void jsonSerializationNeverIncludesThePasswordHash() throws Exception {
        Doctor doctor = new Doctor("Dr. Mehta", "General Medicine");
        doctor.setPasswordHash("$2a$10$somesecretbcrypthash");

        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(doctor);

        assertFalse(json.contains("somesecretbcrypthash"), "password hash leaked into JSON: " + json);
        assertFalse(json.contains("passwordHash"));
        assertTrue(json.contains("Dr. Mehta"));
    }
}
