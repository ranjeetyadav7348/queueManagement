package com.queueflow.doctor;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.DayOfWeek;
import java.time.LocalTime;

@Entity
@Table(name = "doctor_availability")
@Getter
@Setter
@NoArgsConstructor
public class DoctorAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    /** 0=Monday .. 6=Sunday, matching {@link DayOfWeek#getValue()} - 1 */
    @Column(name = "day_of_week", nullable = false)
    private short dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "slot_minutes", nullable = false)
    private short slotMinutes = 10;

    @Column(nullable = false)
    private boolean active = true;

    public DoctorAvailability(Long doctorId, DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, short slotMinutes) {
        this.doctorId = doctorId;
        this.dayOfWeek = (short) (dayOfWeek.getValue() - 1);
        this.startTime = startTime;
        this.endTime = endTime;
        this.slotMinutes = slotMinutes;
    }

    public DayOfWeek toDayOfWeek() {
        return DayOfWeek.of(dayOfWeek + 1);
    }
}
