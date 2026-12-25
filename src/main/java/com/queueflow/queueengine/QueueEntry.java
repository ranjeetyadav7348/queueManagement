package com.queueflow.queueengine;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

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

    /** Null for a walk-in - there's no pre-booked Slot to point at. */
    @Column(name = "slot_id")
    private Long slotId;

    /** The day this entry belongs to, independent of slot_id so walk-ins have one too. */
    @Column(name = "visit_date", nullable = false)
    private LocalDate visitDate;

    @Column(name = "queue_number", nullable = false)
    private int queueNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QueueStatus status = QueueStatus.BOOKED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QueueSource source = QueueSource.WHATSAPP;

    /**
     * Called ahead of non-priority patients without renumbering anyone - queueNumber
     * stays the honest booking-order record; WaitEstimateService ranks by
     * (priority desc, queueNumber asc) instead.
     */
    @Column(nullable = false)
    private boolean priority = false;

    @Column(name = "priority_reason", length = 40)
    private String priorityReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private PaymentStatus paymentStatus = PaymentStatus.NOT_REQUIRED;

    /** Snapshot of the doctor's fee at booking time, so a later fee change doesn't rewrite history. */
    @Column(name = "consult_fee_paise")
    private Long consultFeePaise;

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

    /** What the patient told us when they said they did not attend (free text or a preset reason). */
    @Column(name = "no_show_reason", length = 200)
    private String noShowReason;

    public QueueEntry(Long doctorId, Long patientId, Long slotId, LocalDate visitDate, int queueNumber) {
        this.doctorId = doctorId;
        this.patientId = patientId;
        this.slotId = slotId;
        this.visitDate = visitDate;
        this.queueNumber = queueNumber;
    }
}
