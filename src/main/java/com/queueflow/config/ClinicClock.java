package com.queueflow.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Slot times are stored as clinic-local wall-clock times, but the server (Docker/EC2) runs in
 * UTC - comparing slots against LocalTime.now() there would be hours off. Everything that
 * compares "now" to a slot goes through this clock instead.
 */
@Component
public class ClinicClock {

    private final ZoneId zone;

    public ClinicClock(@Value("${queueflow.timezone:Asia/Kolkata}") String timezone) {
        this.zone = ZoneId.of(timezone);
    }

    public LocalDateTime now() {
        return LocalDateTime.now(zone);
    }

    public LocalDate today() {
        return LocalDate.now(zone);
    }
}
