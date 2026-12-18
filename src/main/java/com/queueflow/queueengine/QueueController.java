package com.queueflow.queueengine;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Minimal doctor console API: today's queue, call next, and status transitions. */
@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueEntryRepository queueEntryRepository;
    private final QueueService queueService;
    private final WaitEstimateService waitEstimateService;

    public record QueueEntryView(Long id, int queueNumber, QueueStatus status, int patientsAhead, int estimatedWaitMinutes) {}

    @GetMapping
    public List<QueueEntryView> today(@RequestParam Long doctorId, @RequestParam(required = false) LocalDate date) {
        LocalDate targetDate = date != null ? date : LocalDate.now();
        return queueEntryRepository.findForDoctorOnDate(doctorId, targetDate).stream()
                .map(e -> {
                    WaitEstimateService.Estimate estimate = waitEstimateService.estimateFor(e);
                    return new QueueEntryView(e.getId(), e.getQueueNumber(), e.getStatus(),
                            estimate.patientsAhead(), estimate.estimatedWaitMinutes());
                })
                .toList();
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
}
