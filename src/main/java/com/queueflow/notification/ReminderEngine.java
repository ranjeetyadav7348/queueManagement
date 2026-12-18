package com.queueflow.notification;

import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatusChangedEvent;
import com.queueflow.queueengine.WaitEstimateService;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * On every queue status change, re-checks everyone still waiting behind it and fires the
 * T-30 / T-20 reminder the moment their estimate crosses that threshold - driven by actual
 * queue movement, not a fixed clock started at booking time (PRD §4).
 *
 * T-30/T-20 sends use pre-approved WhatsApp templates (PRD §9): they're proactive and
 * often outside the 24h session window, so free-form text is not an option here.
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

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueueStatusChanged(QueueStatusChangedEvent event) {
        queueEntryRepository.findForDoctorOnDate(event.doctorId(), event.date()).stream()
                .filter(e -> e.getStatus().isPending())
                .forEach(this::evaluateAndNotify);
    }

    @Transactional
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
                        String.valueOf(estimate.estimatedWaitMinutes()))
        ).subscribe(
                v -> {},
                error -> log.error("Failed to send {} reminder for queue entry {}: {}", type, entry.getId(), error.getMessage())
        );

        NotificationLog logEntry = new NotificationLog(entry.getId(), type, "SENT");
        logEntry.setTenantId(entry.getTenantId());
        notificationLogRepository.save(logEntry);
    }
}
