package com.queueflow.notification;

import com.queueflow.config.ClinicClock;
import com.queueflow.conversation.Messages;
import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Clock-based reminders for booked slots: ~30 minutes and ~15 minutes before the slot
 * starts. Runs from the 10-minute scheduler, and immediately after booking so a patient who
 * books with less than 30 minutes to go gets a "your token is coming very soon" message
 * right away instead of waiting for the next scheduler tick. Plain text (not a template) so it
 * works inside the 24h conversation window without needing template approval.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SlotReminderService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final QueueEntryRepository queueEntryRepository;
    private final SlotRepository slotRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;

    /** Tenant context must already be set. */
    public void sendDueRemindersForToday() {
        queueEntryRepository.findByVisitDateAndStatus(clock.today(), QueueStatus.BOOKED)
                .forEach(this::sendIfDue);
    }

    /** Sends whichever reminder is due for this entry right now, at most once per type. */
    public void sendIfDue(QueueEntry entry) {
        try {
            if (entry.getSlotId() == null || entry.getStatus() != QueueStatus.BOOKED) {
                return;
            }
            Slot slot = slotRepository.findById(entry.getSlotId()).orElse(null);
            if (slot == null) {
                return;
            }
            LocalDateTime start = LocalDateTime.of(slot.getSlotDate(), slot.getStartTime());
            long minutesLeft = Duration.between(clock.now(), start).toMinutes();
            if (minutesLeft < 0 || minutesLeft > 30) {
                return;
            }
            boolean soon = minutesLeft <= 15; // logged as SLOT_T20 (the 'token coming very soon' stage)
            NotificationType type = soon ? NotificationType.SLOT_T20 : NotificationType.SLOT_T30;
            if (notificationLogRepository.existsByQueueEntryIdAndType(entry.getId(), type)) {
                return;
            }
            Patient patient = patientRepository.findById(entry.getPatientId()).orElse(null);
            if (patient == null) {
                return;
            }
            String doctorName = doctorRepository.findById(entry.getDoctorId()).map(Doctor::getName).orElse("");
            String lang = patient.getPreferredLanguage() == null ? "en" : patient.getPreferredLanguage();
            String text = Messages.format(soon ? "slot_token_soon" : "slot_reminder_30", lang,
                    doctorName, slot.getStartTime().format(TIME_FMT), entry.getQueueNumber(), Math.max(minutesLeft, 1));

            whatsAppClient.sendText(patient.getPhoneNumber(), text);

            record(entry, type);
            if (soon) {
                // Booked/caught late: the 30-minute message would now be stale, so skip it.
                if (!notificationLogRepository.existsByQueueEntryIdAndType(entry.getId(), NotificationType.SLOT_T30)) {
                    record(entry, NotificationType.SLOT_T30);
                }
            }
        } catch (RuntimeException e) {
            log.error("Slot reminder failed for queue entry {}", entry.getId(), e);
        }
    }

    private void record(QueueEntry entry, NotificationType type) {
        NotificationLog logEntry = new NotificationLog(entry.getId(), type, "SENT");
        logEntry.setTenantId(entry.getTenantId());
        notificationLogRepository.save(logEntry);
    }
}
