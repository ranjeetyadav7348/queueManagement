package com.queueflow.queueengine;

import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Minimal doctor/front-desk console API: today's queue, call next, and status transitions. */
@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueEntryRepository queueEntryRepository;
    private final QueueService queueService;
    private final WaitEstimateService waitEstimateService;
    private final PatientService patientService;

    public record QueueEntryView(
            Long id, int queueNumber, QueueStatus status, QueueSource source,
            boolean priority, String priorityReason, PaymentStatus paymentStatus,
            int patientsAhead, int estimatedWaitMinutes) {}

    @GetMapping
    public List<QueueEntryView> today(@RequestParam Long doctorId, @RequestParam(required = false) LocalDate date) {
        LocalDate targetDate = date != null ? date : LocalDate.now();
        return queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(doctorId, targetDate).stream()
                .map(e -> {
                    WaitEstimateService.Estimate estimate = waitEstimateService.estimateFor(e);
                    return new QueueEntryView(e.getId(), e.getQueueNumber(), e.getStatus(), e.getSource(),
                            e.isPriority(), e.getPriorityReason(), e.getPaymentStatus(),
                            estimate.patientsAhead(), estimate.estimatedWaitMinutes());
                })
                .toList();
    }

    public record WalkInRequest(String phoneNumber, String name, short age, String sex, String language) {}

    /** Front desk adds a walk-in straight into today's live queue, alongside WhatsApp bookings (PRD §6). */
    @PostMapping("/doctors/{doctorId}/walk-in")
    public ResponseEntity<QueueEntry> addWalkIn(@PathVariable Long doctorId, @RequestBody WalkInRequest request) {
        Patient patient = patientService.upsert(
                request.phoneNumber(), request.name(), request.age(), request.sex(),
                request.language() != null ? request.language() : "en");
        return ResponseEntity.ok(queueService.bookWalkIn(doctorId, patient.getId()));
    }

    @PostMapping("/doctors/{doctorId}/call-next")
    public ResponseEntity<QueueEntry> callNext(@PathVariable Long doctorId) {
        return ResponseEntity.ok(queueService.callNext(doctorId));
    }

    @PostMapping("/entries/{queueEntryId}/arrived")
    public ResponseEntity<QueueEntry> markArrived(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.markArrived(queueEntryId));
    }

    @PostMapping("/entries/{queueEntryId}/done")
    public ResponseEntity<QueueEntry> markDone(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.markDone(queueEntryId));
    }

    @PostMapping("/entries/{queueEntryId}/skip")
    public ResponseEntity<QueueEntry> skip(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.skip(queueEntryId));
    }

    @PostMapping("/entries/{queueEntryId}/no-show")
    public ResponseEntity<QueueEntry> noShow(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.markNoShow(queueEntryId));
    }

    @PostMapping("/entries/{queueEntryId}/cancel")
    public ResponseEntity<QueueEntry> cancel(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.cancel(queueEntryId));
    }

    public record PriorityRequest(String reason) {}

    /** Flags a patient (senior citizen, emergency, ...) to be called ahead of non-priority patients - see QueueEntry.priority. */
    @PostMapping("/entries/{queueEntryId}/priority")
    public ResponseEntity<QueueEntry> markPriority(@PathVariable Long queueEntryId, @RequestBody PriorityRequest request) {
        return ResponseEntity.ok(queueService.markPriority(queueEntryId, request.reason()));
    }

    @PostMapping("/entries/{queueEntryId}/mark-paid")
    public ResponseEntity<QueueEntry> markPaid(@PathVariable Long queueEntryId) {
        return ResponseEntity.ok(queueService.markPaid(queueEntryId));
    }
}
