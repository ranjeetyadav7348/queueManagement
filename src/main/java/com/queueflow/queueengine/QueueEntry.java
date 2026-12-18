package com.queueflow.queueengine;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "queue_entry")
@Getter
@Setter
@NoArgsConstructor
public class QueueEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "doctor_id", nullable = false)
    private Long doctorId;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "slot_id", nullable = false)
    private Long slotId;

    @Column(name = "queue_number", nullable = false)
    private int queueNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QueueStatus status = QueueStatus.BOOKED;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt = Instant.now();

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "called_at")
    private Instant calledAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "consult_duration_seconds")
    private Integer consultDurationSeconds;

    public QueueEntry(Long doctorId, Long patientId, Long slotId, int queueNumber) {
        this.doctorId = doctorId;
        this.patientId = patientId;
        this.slotId = slotId;
        this.queueNumber = queueNumber;
    }
}
