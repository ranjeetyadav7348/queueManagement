package com.queueflow.notification;

import com.queueflow.config.ClinicClock;
import com.queueflow.conversation.Messages;
import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorRepository;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueService;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Closes the loop on appointments whose slot has ended but were never marked: the patient is
 * asked "did you attend? Yes/No" and staff can mark it from WhatsApp. Either way the result
 * lands on the queue entry (DONE = attended, NO_SHOW = missed) so reports stay accurate.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AttendanceService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");

    private final QueueEntryRepository queueEntryRepository;
    private final SlotRepository slotRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NotificationLogRepository notificationLogRepository;
    private final QueueService queueService;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;

    public record Pending(Long entryId, Long doctorId, String doctorName, int queueNumber, String patientName,
                          LocalTime slotStart, LocalTime slotEnd) {}

    /** Today's still-BOOKED entries whose slot has already ended. Tenant context must be set. */
    public List<Pending> pendingPastSlots(Collection<Long> doctorIds) {
        Map<Long, Doctor> doctors = doctorRepository.findAllById(doctorIds).stream()
                .collect(Collectors.toMap(Doctor::getId, Function.identity()));
        List<Pending> out = new ArrayList<>();
        for (QueueEntry e : queueEntryRepository.findByVisitDateAndStatus(clock.today(), QueueStatus.BOOKED)) {
            if (!doctors.containsKey(e.getDoctorId()) || e.getSlotId() == null) continue;
            Slot slot = slotRepository.findById(e.getSlotId()).orElse(null);
            if (slot == null || !slotEnded(slot)) continue;
            String name = patientRepository.findById(e.getPatientId()).map(Patient::getName).orElse("(unknown)");
            out.add(new Pending(e.getId(), e.getDoctorId(), doctors.get(e.getDoctorId()).getName(),
                    e.getQueueNumber(), name, slot.getStartTime(), slot.getEndTime()));
        }
        out.sort(Comparator.comparing(Pending::slotStart).thenComparing(Pending::queueNumber));
        return out;
    }

    /** @return false if the entry is missing or was already resolved (done / cancelled / no-show). */
    public boolean record(Long entryId, boolean attended) {
        QueueEntry entry = queueEntryRepository.findById(entryId).orElse(null);
        if (entry == null || entry.getStatus().isTerminal()) {
            return false;
        }
        if (attended) {
            queueService.markDone(entryId);
        } else {
            queueService.markNoShow(entryId);
        }
        return true;
    }

    /** A patient's answer to "did you attend?", already recorded on the queue entry. */
    public record Answer(Long entryId, boolean attended, Patient patient) {}

    /**
     * Patient tapped Yes/No on the "did you attend?" prompt: pt:att:y|n:<entryId>. Records the
     * result and returns it; the conversation engine decides what to say and what happens next.
     * Empty if the tap is malformed, isn't from the patient's own number, or was already answered.
     */
    public Optional<Answer> handlePatientReply(String fromPhone, String input) {
        String[] parts = input.split(":");
        if (parts.length != 4) return Optional.empty();
        boolean attended = "y".equals(parts[2]);
        Long entryId;
        try {
            entryId = Long.valueOf(parts[3]);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
        QueueEntry entry = queueEntryRepository.findById(entryId).orElse(null);
        Patient patient = entry == null ? null : patientRepository.findById(entry.getPatientId()).orElse(null);
        // Ids are guessable, so only the patient's own number may answer for their booking.
        if (patient == null || !sameNumber(patient.getPhoneNumber(), fromPhone)) {
            return Optional.empty();
        }
        return record(entryId, attended) ? Optional.of(new Answer(entryId, attended, patient)) : Optional.empty();
    }

    /** This patient's still-BOOKED appointments whose slot has already ended (oldest first). */
    public List<Pending> pendingForPatient(Long patientId) {
        List<Pending> out = new ArrayList<>();
        for (QueueEntry e : queueEntryRepository.findByPatientIdAndStatusIn(patientId, List.of(QueueStatus.BOOKED))) {
            if (e.getSlotId() == null) continue;
            Slot slot = slotRepository.findById(e.getSlotId()).orElse(null);
            if (slot == null || !slotEnded(slot)) continue;
            String doctorName = doctorRepository.findById(e.getDoctorId()).map(Doctor::getName).orElse("");
            out.add(new Pending(e.getId(), e.getDoctorId(), doctorName, e.getQueueNumber(), "", slot.getStartTime(), slot.getEndTime()));
        }
        out.sort(Comparator.comparing(Pending::entryId));
        return out;
    }

    /**
     * Asks "did you visit?" with Yes/No buttons. {@code leadIn} uses the "welcome back, before we
     * continue" wording (patient just messaged us) instead of the scheduler's plain follow-up.
     * Logged like the scheduler's prompt so it isn't sent a second time.
     */
    public void askAttendance(Patient patient, Pending p, boolean leadIn) {
        String lang = patient.getPreferredLanguage() == null ? "en" : patient.getPreferredLanguage();
        whatsAppClient.sendInteractiveButtons(patient.getPhoneNumber(),
                Messages.format(leadIn ? "attend_ask_first" : "attend_ask", lang, p.doctorName(), p.slotStart().format(TIME_FMT)),
                List.of(new WhatsAppClient.Button("pt:att:y:" + p.entryId(), yes(lang)),
                        new WhatsAppClient.Button("pt:att:n:" + p.entryId(), no(lang))));
        if (!notificationLogRepository.existsByQueueEntryIdAndType(p.entryId(), NotificationType.ATTEND_ASK)) {
            NotificationLog logEntry = new NotificationLog(p.entryId(), NotificationType.ATTEND_ASK, "SENT");
            logEntry.setTenantId(patient.getTenantId());
            notificationLogRepository.save(logEntry);
        }
    }

    /** Stores the reason a patient gave for not attending. */
    public void saveNoShowReason(Long entryId, String reason) {
        queueEntryRepository.findById(entryId).ifPresent(entry -> {
            entry.setNoShowReason(reason.length() > 200 ? reason.substring(0, 200) : reason);
            queueEntryRepository.save(entry);
        });
    }

    /** Scheduler entry point (tenant context set): asks once per entry after its slot ends. */
    public void sendPatientPrompts() {
        List<Long> doctorIds = doctorRepository.findByActiveTrue().stream().map(Doctor::getId).toList();
        List<Pending> pending = pendingPastSlots(doctorIds);
        int sent = 0, alreadyAsked = 0, failed = 0;
        for (Pending p : pending) {
            try {
                if (notificationLogRepository.existsByQueueEntryIdAndType(p.entryId(), NotificationType.ATTEND_ASK)) {
                    alreadyAsked++;
                    continue;
                }
                QueueEntry entry = queueEntryRepository.findById(p.entryId()).orElse(null);
                Patient patient = entry == null ? null : patientRepository.findById(entry.getPatientId()).orElse(null);
                if (patient == null) continue;
                String lang = patient.getPreferredLanguage() == null ? "en" : patient.getPreferredLanguage();
                whatsAppClient.sendInteractiveButtons(patient.getPhoneNumber(),
                        Messages.format("attend_ask", lang, p.doctorName(), p.slotStart().format(TIME_FMT)),
                        List.of(new WhatsAppClient.Button("pt:att:y:" + p.entryId(), yes(lang)),
                                new WhatsAppClient.Button("pt:att:n:" + p.entryId(), no(lang))));
                NotificationLog logEntry = new NotificationLog(p.entryId(), NotificationType.ATTEND_ASK, "SENT");
                logEntry.setTenantId(entry.getTenantId());
                notificationLogRepository.save(logEntry);
                sent++;
                log.info("Attendance prompt sent: queue entry {}", p.entryId());
            } catch (RuntimeException e) {
                failed++;
                log.error("Attendance prompt failed for queue entry {}", p.entryId(), e);
            }
        }
        log.info("Attendance prompts: now={} past-slot entries awaiting attendance={} sent={} alreadyAsked={} failed={}",
                clock.now(), pending.size(), sent, alreadyAsked, failed);
    }

    private boolean slotEnded(Slot slot) {
        return LocalDateTime.of(slot.getSlotDate(), slot.getEndTime()).isBefore(clock.now());
    }

    private static boolean sameNumber(String a, String b) {
        String x = tail(a), y = tail(b);
        return !x.isEmpty() && x.equals(y);
    }

    private static String tail(String s) {
        String d = s == null ? "" : s.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    private static String yes(String lang) {
        return switch (lang) { case "hi" -> "हाँ"; case "ta" -> "ஆம்"; default -> "Yes"; };
    }

    private static String no(String lang) {
        return switch (lang) { case "hi" -> "नहीं"; case "ta" -> "இல்லை"; default -> "No"; };
    }
}
