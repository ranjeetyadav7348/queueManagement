package com.queueflow.reports;

import com.queueflow.doctor.DoctorRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

/**
 * "The data a clinic needs to actually fix its schedule" (PRD §6) - no-show rate and
 * average wait aren't useful per-day, they're useful as a trend across a range, and peak
 * hours/days only mean anything aggregated. This is the range version of DailyReportService.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final QueueEntryRepository queueEntryRepository;
    private final DoctorRepository doctorRepository;

    public record DoctorRangeSummary(
            Long doctorId, String doctorName, int totalBooked, int totalSeen, int totalNoShow,
            double noShowRatePercent, Double avgWaitMinutes
    ) {}

    public record AnalyticsSummary(
            List<DoctorRangeSummary> byDoctor,
            Map<Integer, Long> bookingsByHourOfDay,
            Map<DayOfWeek, Long> bookingsByDayOfWeek
    ) {}

    public AnalyticsSummary summarize(LocalDate from, LocalDate to) {
        List<QueueEntry> entries = queueEntryRepository.findByVisitDateBetween(from, to);

        List<DoctorRangeSummary> byDoctor = entries.stream()
                .collect(Collectors.groupingBy(QueueEntry::getDoctorId))
                .entrySet().stream()
                .map(e -> summarizeDoctor(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(DoctorRangeSummary::doctorName))
                .toList();

        Map<Integer, Long> byHour = entries.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getBookedAt().atZone(ZoneId.systemDefault()).getHour(),
                        Collectors.counting()));

        Map<DayOfWeek, Long> byDayOfWeek = entries.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getVisitDate().getDayOfWeek(),
                        Collectors.counting()));

        return new AnalyticsSummary(byDoctor, byHour, byDayOfWeek);
    }

    private DoctorRangeSummary summarizeDoctor(Long doctorId, List<QueueEntry> entries) {
        String name = doctorRepository.findById(doctorId)
                .map(com.queueflow.doctor.Doctor::getName).orElse("Unknown");

        int seen = (int) entries.stream().filter(e -> e.getStatus() == QueueStatus.DONE).count();
        int noShow = (int) entries.stream().filter(e -> e.getStatus() == QueueStatus.NO_SHOW).count();
        int concluded = seen + noShow; // no-show rate is meaningless against entries still pending
        double noShowRate = concluded == 0 ? 0.0 : (noShow * 100.0) / concluded;

        OptionalDouble avgSeconds = entries.stream()
                .filter(e -> e.getStatus() == QueueStatus.DONE && e.getConsultDurationSeconds() != null)
                .mapToInt(QueueEntry::getConsultDurationSeconds)
                .average();
        Double avgWaitMinutes = avgSeconds.isPresent() ? avgSeconds.getAsDouble() / 60.0 : null;

        return new DoctorRangeSummary(doctorId, name, entries.size(), seen, noShow, noShowRate, avgWaitMinutes);
    }
}
