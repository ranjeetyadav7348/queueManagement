package com.queueflow.scheduling;

import com.queueflow.config.ClinicClock;
import com.queueflow.conversation.Messages;
import com.queueflow.doctor.DoctorAvailability;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueService;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.whatsapp.WhatsAppClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lets a doctor shape their own schedule from WhatsApp: close a day (or the rest of today),
 * reopen it, or extend today's slots.
 *
 * A closed slot is simply a slot with capacity 0, so no schema change is needed: patients are
 * only offered slots with spare capacity, and the nightly generator skips any date that already
 * has slots, so a closed day is never silently regenerated. Reopening sets capacity back to 1.
 *
 * Tenant context must already be set by the caller (the WhatsApp router does this).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DoctorSlotService {

    /** Furthest ahead (in days, including today) a doctor can close/reopen - matches the generation window. */
    public static final int MAX_DAYS_AHEAD = 13;
    private static final int DEFAULT_SLOT_MINUTES = 10;
    private static final int LAST_MINUTE_OF_DAY = 23 * 60 + 59;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);

    private final SlotRepository slotRepository;
    private final QueueEntryRepository queueEntryRepository;
    private final QueueService queueService;
    private final PatientRepository patientRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final WhatsAppClient whatsAppClient;
    private final ClinicClock clock;

    public record DaySummary(LocalDate date, int totalSlots, int openSlots, int bookedPatients,
                             LocalTime firstStart, LocalTime lastEnd) {
        public boolean hasSlots() { return totalSlots > 0; }
        public boolean closed() { return totalSlots > 0 && openSlots == 0; }
    }

    public record CloseResult(int slotsClosed, int patientsCancelled) {}

    public record ExtendResult(int slotsAdded, LocalTime newEnd) {}

    public static boolean withinWindow(LocalDate date, LocalDate today) {
        return !date.isBefore(today) && !date.isAfter(today.plusDays(MAX_DAYS_AHEAD));
    }

    @Transactional(readOnly = true)
    public List<DaySummary> summarize(Long doctorId, LocalDate from, int days) {
        LocalDate to = from.plusDays(days - 1L);
        List<Slot> slots = slotRepository.findByDoctorIdAndSlotDateBetweenOrderBySlotDateAscStartTimeAsc(doctorId, from, to);
        List<DaySummary> out = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            LocalDate date = from.plusDays(i);
            List<Slot> day = slots.stream().filter(s -> s.getSlotDate().equals(date)).toList();
            out.add(new DaySummary(date, day.size(),
                    (int) day.stream().filter(s -> s.getCapacity() > 0).count(),
                    day.stream().mapToInt(Slot::getBookedCount).sum(),
                    day.isEmpty() ? null : day.get(0).getStartTime(),
                    day.isEmpty() ? null : day.stream().map(Slot::getEndTime).max(LocalTime::compareTo).orElse(null)));
        }
        return out;
    }

    /** How many patients would be cancelled if this day (or the rest of today) were closed. */
    @Transactional(readOnly = true)
    public int bookedPatientsAffected(Long doctorId, LocalDate date) {
        int n = 0;
        for (Slot slot : closableSlots(doctorId, date)) {
            n += queueEntryRepository.findBySlotIdAndStatus(slot.getId(), QueueStatus.BOOKED).size();
        }
        return n;
    }

    /**
     * Closes every slot on {@code date} that hasn't started yet (for a future date: all of them),
     * cancels the patients booked into them and tells each patient.
     */
    @Transactional
    public CloseResult closeDay(Long doctorId, String doctorName, LocalDate date) {
        int closed = 0;
        int cancelled = 0;
        for (Slot slot : closableSlots(doctorId, date)) {
            for (QueueEntry entry : queueEntryRepository.findBySlotIdAndStatus(slot.getId(), QueueStatus.BOOKED)) {
                queueService.cancel(entry.getId());
                notifyCancelled(entry, doctorName, slot);
                cancelled++;
            }
            Slot fresh = slotRepository.findById(slot.getId()).orElse(slot); // cancel() already adjusted bookedCount
            if (fresh.getCapacity() > 0) {
                fresh.setCapacity((short) 0);
                slotRepository.save(fresh);
                closed++;
            }
        }
        log.info("Doctor {} closed {}: {} slots closed, {} patients cancelled", doctorId, date, closed, cancelled);
        return new CloseResult(closed, cancelled);
    }

    /** Reopens closed slots on {@code date} (only ones that haven't started yet). @return slots reopened */
    @Transactional
    public int reopenDay(Long doctorId, LocalDate date) {
        int reopened = 0;
        for (Slot slot : slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(doctorId, date)) {
            if (slot.getCapacity() == 0 && startsInFuture(slot)) {
                slot.setCapacity((short) 1);
                slotRepository.save(slot);
                reopened++;
            }
        }
        log.info("Doctor {} reopened {}: {} slots", doctorId, date, reopened);
        return reopened;
    }

    /** Adds {@code minutes} worth of slots to the end of today's schedule (never in the past, never past midnight). */
    @Transactional
    public ExtendResult extendToday(Long doctorId, Long tenantId, int minutes) {
        LocalDate today = clock.today();
        List<Slot> existing = slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(doctorId, today);
        int slotMinutes = slotMinutesFor(doctorId, today, existing);

        int startMinute = existing.stream().mapToInt(s -> toMinutes(s.getEndTime())).max().orElse(0);
        LocalTime nowTime = clock.now().toLocalTime();
        int nextBoundary = ((toMinutes(nowTime) / slotMinutes) + 1) * slotMinutes; // next slot boundary after now
        startMinute = Math.max(startMinute, nextBoundary);

        int count = minutes / slotMinutes;
        int added = 0;
        LocalTime newEnd = null;
        for (int i = 0; i < count; i++) {
            int s = startMinute + i * slotMinutes;
            int e = s + slotMinutes;
            if (e > LAST_MINUTE_OF_DAY) break;
            LocalTime start = LocalTime.of(s / 60, s % 60);
            if (slotRepository.findByDoctorIdAndSlotDateAndStartTime(doctorId, today, start).isPresent()) continue;
            Slot slot = new Slot(doctorId, today, start, LocalTime.of(e / 60, e % 60), (short) 1);
            slot.setTenantId(tenantId);
            slotRepository.save(slot);
            newEnd = slot.getEndTime();
            added++;
        }
        log.info("Doctor {} extended today by {} slots (until {})", doctorId, added, newEnd);
        return new ExtendResult(added, newEnd);
    }

    // ---- helpers ---------------------------------------------------------

    private List<Slot> closableSlots(Long doctorId, LocalDate date) {
        return slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(doctorId, date).stream()
                .filter(this::startsInFuture).toList();
    }

    private boolean startsInFuture(Slot slot) {
        return LocalDateTime.of(slot.getSlotDate(), slot.getStartTime()).isAfter(clock.now());
    }

    private int slotMinutesFor(Long doctorId, LocalDate date, List<Slot> existing) {
        if (!existing.isEmpty()) {
            Slot last = existing.get(existing.size() - 1);
            long m = Duration.between(last.getStartTime(), last.getEndTime()).toMinutes();
            if (m > 0) return (int) m;
        }
        return availabilityRepository.findByDoctorIdAndActiveTrue(doctorId).stream()
                .filter(a -> a.toDayOfWeek() == date.getDayOfWeek())
                .map(DoctorAvailability::getSlotMinutes)
                .findFirst().map(Short::intValue).orElse(DEFAULT_SLOT_MINUTES);
    }

    private void notifyCancelled(QueueEntry entry, String doctorName, Slot slot) {
        try {
            Patient patient = patientRepository.findById(entry.getPatientId()).orElse(null);
            if (patient == null) return;
            String lang = patient.getPreferredLanguage() == null ? "en" : patient.getPreferredLanguage();
            LocalDate today = clock.today();
            String when = dayLabel(lang, slot.getSlotDate(), today);
            whatsAppClient.sendText(patient.getPhoneNumber(), Messages.format("slot_closed_by_doctor", lang,
                    doctorName, slot.getStartTime().format(TIME_FMT), when));
        } catch (RuntimeException e) {
            log.error("Could not notify patient of cancelled queue entry {}", entry.getId(), e);
        }
    }

    private static String dayLabel(String lang, LocalDate date, LocalDate today) {
        boolean isToday = date.equals(today);
        boolean isTomorrow = date.equals(today.plusDays(1));
        if (!isToday && !isTomorrow) return date.format(DAY_FMT);
        return switch (lang) {
            case "hi" -> isToday ? "आज" : "कल";
            case "ta" -> isToday ? "இன்று" : "நாளை";
            default -> isToday ? "today" : "tomorrow";
        };
    }

    private static int toMinutes(LocalTime t) {
        return t.getHour() * 60 + t.getMinute();
    }
}
