package com.queueflow.reports;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.Doctor;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Per-doctor admin dashboard: who was booked today, who attended, who missed or cancelled,
 * with names and phone numbers so the clinic can call people back. Scoped to the logged-in
 * doctor (JWT) - one doctor's login never shows another doctor's patients.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DoctorDashboardController {

    private final QueueEntryRepository queueEntryRepository;
    private final PatientRepository patientRepository;
    private final SlotRepository slotRepository;
    private final ClinicClock clock;

    public record Summary(int total, int attended, int waiting, int missed, int cancelled) {}

    public record Row(Long queueEntryId, int queueNumber, String patientName, String phoneNumber,
                      LocalTime slotStart, LocalTime slotEnd, QueueStatus status, String category) {}

    public record Dashboard(Long doctorId, String doctorName, LocalDate date, Summary summary, List<Row> patients) {}

    @GetMapping
    public Dashboard dashboard(@AuthenticationPrincipal Doctor doctor, @RequestParam(required = false) LocalDate date) {
        LocalDate day = date != null ? date : clock.today();
        List<QueueEntry> entries = queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(doctor.getId(), day);

        Map<Long, Patient> patients = patientRepository
                .findAllById(entries.stream().map(QueueEntry::getPatientId).distinct().toList())
                .stream().collect(Collectors.toMap(Patient::getId, Function.identity()));
        Map<Long, Slot> slots = slotRepository
                .findAllById(entries.stream().map(QueueEntry::getSlotId).filter(java.util.Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Slot::getId, Function.identity()));

        List<Row> rows = entries.stream().map(e -> {
            Patient p = patients.get(e.getPatientId());
            Slot s = e.getSlotId() == null ? null : slots.get(e.getSlotId());
            return new Row(e.getId(), e.getQueueNumber(),
                    p != null ? p.getName() : "(unknown)", p != null ? p.getPhoneNumber() : null,
                    s != null ? s.getStartTime() : null, s != null ? s.getEndTime() : null,
                    e.getStatus(), category(e.getStatus()));
        }).toList();

        Summary summary = new Summary(rows.size(), count(rows, "ATTENDED"), count(rows, "WAITING"),
                count(rows, "MISSED"), count(rows, "CANCELLED"));
        return new Dashboard(doctor.getId(), doctor.getName(), day, summary, rows);
    }

    private static String category(QueueStatus status) {
        return switch (status) {
            case ARRIVED, IN_CONSULT, DONE -> "ATTENDED";
            case BOOKED -> "WAITING";
            case NO_SHOW, SKIPPED -> "MISSED";
            case CANCELLED -> "CANCELLED";
        };
    }

    private static int count(List<Row> rows, String category) {
        return (int) rows.stream().filter(r -> r.category().equals(category)).count();
    }
}
