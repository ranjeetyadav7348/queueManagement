package com.queueflow.notification;

import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * No-show prediction (PRD §6): a patient with a history of no-shows gets a confirmation
 * nudge the morning of their visit, rather than the clinic just discovering the empty
 * slot in real time. Deliberately only targets patients who've actually no-showed before -
 * nudging everyone every morning would just be spam, and the PRD is specific that this is
 * about the chronic-overbooking-problem patients, not a blanket reminder.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MorningConfirmationScheduler {

    private static final String NUDGE_TEMPLATE_NAME = "morning_confirmation_nudge";

    private final QueueEntryRepository queueEntryRepository;
    private final PatientRepository patientRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final com.queueflow.doctor.DoctorRepository doctorRepository;
    private final WhatsAppClient whatsAppClient;
    private final TenantService tenantService;

    @Scheduled(cron = "0 0 7 * * *") // 07:00 every day
    @SchedulerLock(name = "morning-confirmation-nudges", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void sendMorningNudges() {
        for (Long tenantId : tenantService.listActiveTenantIds()) {
            TenantContext.setTenantId(tenantId);
            try {
                sendNudgesForCurrentTenant();
            } finally {
                TenantContext.clear();
            }
        }
    }

    // Not @Transactional itself (self-invocation from sendMorningNudges wouldn't honor it
    // anyway) - each repository/send call below is fine running outside a shared transaction.
    void sendNudgesForCurrentTenant() {
        LocalDate today = LocalDate.now();
        List<QueueEntry> todaysBookings = queueEntryRepository.findByVisitDateAndStatus(today, QueueStatus.BOOKED);

        for (QueueEntry entry : todaysBookings) {
            if (notificationLogRepository.existsByQueueEntryIdAndType(entry.getId(), NotificationType.CONFIRMATION_NUDGE)) {
                continue;
            }
            boolean hasNoShowHistory = queueEntryRepository.existsByPatientIdAndStatus(entry.getPatientId(), QueueStatus.NO_SHOW);
            if (!hasNoShowHistory) {
                continue;
            }
            sendNudge(entry);
        }
    }

    private void sendNudge(QueueEntry entry) {
        Patient patient = patientRepository.findById(entry.getPatientId()).orElse(null);
        if (patient == null) {
            log.warn("Skipping morning nudge for queue entry {} - patient not found", entry.getId());
            return;
        }
        String doctorName = doctorRepository.findById(entry.getDoctorId())
                .map(com.queueflow.doctor.Doctor::getName).orElse("");

        whatsAppClient.sendTemplateMessage(
                entry.getTenantId(),
                patient.getPhoneNumber(),
                NUDGE_TEMPLATE_NAME,
                patient.getPreferredLanguage(),
                List.of(String.valueOf(entry.getQueueNumber()), doctorName));

        NotificationLog logEntry = new NotificationLog(entry.getId(), NotificationType.CONFIRMATION_NUDGE, "SENT");
        logEntry.setTenantId(entry.getTenantId());
        notificationLogRepository.save(logEntry);
    }
}
