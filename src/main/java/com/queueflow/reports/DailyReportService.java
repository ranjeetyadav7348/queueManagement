package com.queueflow.reports;

import com.queueflow.doctor.Doctor;
import com.queueflow.doctor.DoctorService;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * The end-of-day numbers a clinic admin actually wants: how many patients each doctor
 * saw, how many never showed up, and how long people actually waited - the data to
 * fix tomorrow's schedule with, instead of reconstructing it from memory (PRD §6).
 */
@Service
@RequiredArgsConstructor
public class DailyReportService {

    private final DoctorService doctorService;
    private final QueueEntryRepository queueEntryRepository;

    public record DoctorDaySummary(
            Long doctorId, String doctorName, int totalBooked,
            int seen, int noShow, int skipped, int cancelled,
            Double avgWaitMinutes
    ) {}

    public List<DoctorDaySummary> summarize(LocalDate date) {
        return doctorService.listActiveDoctors().stream()
                .map(doctor -> summarizeForDoctor(doctor, date))
                .toList();
    }

    private DoctorDaySummary summarizeForDoctor(Doctor doctor, LocalDate date) {
        List<QueueEntry> entries = queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(doctor.getId(), date);

        int seen = countByStatus(entries, QueueStatus.DONE);
        int noShow = countByStatus(entries, QueueStatus.NO_SHOW);
        int skipped = countByStatus(entries, QueueStatus.SKIPPED);
        int cancelled = countByStatus(entries, QueueStatus.CANCELLED);

        java.util.OptionalDouble avgSeconds = entries.stream()
                .filter(e -> e.getStatus() == QueueStatus.DONE && e.getConsultDurationSeconds() != null)
                .mapToInt(QueueEntry::getConsultDurationSeconds)
                .average();
        Double avgWaitMinutes = avgSeconds.isPresent() ? avgSeconds.getAsDouble() / 60.0 : null;

        return new DoctorDaySummary(doctor.getId(), doctor.getName(), entries.size(), seen, noShow, skipped, cancelled, avgWaitMinutes);
    }

    private int countByStatus(List<QueueEntry> entries, QueueStatus status) {
        return (int) entries.stream().filter(e -> e.getStatus() == status).count();
    }
}
