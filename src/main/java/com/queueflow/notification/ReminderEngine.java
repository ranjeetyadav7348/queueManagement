package com.queueflow.notification;

import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatusChangedEvent;
import com.queueflow.queueengine.WaitEstimateService;
import com.queueflow.tenant.TenantContext;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * On every queue status change, re-checks everyone still waiting behind it and fires the
 * T-30 / T-20 reminder the moment their estimate crosses that threshold - driven by actual
 * queue movement, not a fixed clock started at booking time (PRD §4).
 *
 * T-30/T-20 sends use pre-approved WhatsApp templates (PRD §9): they're proactive and
 * often outside the 24h session window, so free-form text is not an option here.
 *
 * {@code @Async} matters here, not just as a performance nicety: {@code AFTER_COMMIT}
 * fires synchronously inside the committing transaction's own {@code commit()} call stack
 * (via {@code afterCompletion()}), while Spring is still tearing down that transaction's
 * resources. Any new DB write started from there - like this class's own {@code save()}
 * calls - runs in a half-cleaned-up resource state where Hibernate's IDENTITY key
 * generation silently comes back null. Running this handler on its own thread via
 * {@code @Async} (see {@code @EnableAsync} on the application class) lets the original
 * transaction's commit() return completely before this one starts its own fresh
 * transactions - confirmed by reproducing the null-ID failure without this annotation and
 * seeing it disappear with it.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ReminderEngine {

    private static final String REMINDER_TEMPLATE_NAME = "queue_wait_reminder";

    private final QueueEntryRepository queueEntryRepository;
    private final WaitEstimateService waitEstimateService;
    private final NotificationLogRepository notificationLogRepository;
    private final PatientRepository patientRepository;
    private final com.queueflow.doctor.DoctorRepository doctorRepository;
    private final WhatsAppClient whatsAppClient;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueueStatusChanged(QueueStatusChangedEvent event) {
        // @Async runs this on a fresh thread - TenantContext is a ThreadLocal and starts
        // empty here, so every RLS-protected query below needs it set explicitly from the
        // event rather than assuming it's still whatever the originating request had.
        TenantContext.setTenantId(event.tenantId());
        try {
            queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(event.doctorId(), event.date()).stream()
                    .filter(e -> e.getStatus().isPending())
                    .forEach(this::evaluateAndNotify);
        } finally {
            TenantContext.clear();
        }
    }

    // Not @Transactional itself (self-invocation from onQueueStatusChanged wouldn't honor
    // it anyway) - each repository call below gets its own transaction from Spring Data,
    // which is exactly what's needed now that this runs on a fresh async thread with no
    // ambient transaction to nest inside of.
    void evaluateAndNotify(QueueEntry entry) {
        WaitEstimateService.Estimate estimate = waitEstimateService.estimateFor(entry);

        if (estimate.estimatedWaitMinutes() <= 30) {
            sendIfNotAlreadySent(entry, NotificationType.T30, estimate);
        }
        if (estimate.estimatedWaitMinutes() <= 20) {
            sendIfNotAlreadySent(entry, NotificationType.T20, estimate);
        }
    }

    private void sendIfNotAlreadySent(QueueEntry entry, NotificationType type, WaitEstimateService.Estimate estimate) {
        if (notificationLogRepository.existsByQueueEntryIdAndType(entry.getId(), type)) {
            return;
        }
        Patient patient = patientRepository.findById(entry.getPatientId()).orElse(null);
        if (patient == null) {
            log.warn("Skipping reminder for queue entry {} - patient not found", entry.getId());
            return;
        }
        String doctorName = doctorRepository.findById(entry.getDoctorId())
                .map(com.queueflow.doctor.Doctor::getName).orElse("");

        whatsAppClient.sendTemplateMessage(
                entry.getTenantId(),
                patient.getPhoneNumber(),
                REMINDER_TEMPLATE_NAME,
                patient.getPreferredLanguage(),
                java.util.List.of(
                        String.valueOf(entry.getQueueNumber()),
                        doctorName,
                        String.valueOf(estimate.patientsAhead()),
                        String.valueOf(estimate.estimatedWaitMinutes())));

        NotificationLog logEntry = new NotificationLog(entry.getId(), type, "SENT");
        logEntry.setTenantId(entry.getTenantId());
        notificationLogRepository.save(logEntry);
    }
}
