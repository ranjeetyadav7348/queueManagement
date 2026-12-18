package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * The estimate that actually matters to a waiting patient: how many people are still
 * ahead of them, multiplied by how long this doctor is <em>actually</em> taking per
 * patient today - not the slot length printed on the schedule.
 */
@Service
@RequiredArgsConstructor
public class WaitEstimateService {

    private final QueueEntryRepository queueEntryRepository;
    private final SlotRepository slotRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final QueueflowProperties properties;

    public record Estimate(int patientsAhead, int estimatedWaitMinutes) {}

    public Estimate estimateFor(QueueEntry entry) {
        LocalDate date = slotRepository.findById(entry.getSlotId())
                .map(Slot::getSlotDate)
                .orElseThrow(() -> new IllegalStateException("Slot not found: " + entry.getSlotId()));

        List<QueueEntry> dayEntries = queueEntryRepository.findForDoctorOnDate(entry.getDoctorId(), date);

        int patientsAhead = (int) dayEntries.stream()
                .filter(e -> e.getQueueNumber() < entry.getQueueNumber())
                .filter(e -> e.getStatus().isPending() || e.getStatus() == QueueStatus.IN_CONSULT)
                .count();

        int avgConsultSeconds = averageConsultSeconds(dayEntries, entry.getDoctorId(), date);
        int estimatedWaitMinutes = Math.round(patientsAhead * avgConsultSeconds / 60f);
        return new Estimate(patientsAhead, estimatedWaitMinutes);
    }

    private int averageConsultSeconds(List<QueueEntry> dayEntries, Long doctorId, LocalDate date) {
        List<Integer> completedDurations = dayEntries.stream()
                .filter(e -> e.getStatus() == QueueStatus.DONE && e.getConsultDurationSeconds() != null)
                .map(QueueEntry::getConsultDurationSeconds)
                .toList();

        if (!completedDurations.isEmpty()) {
            return (int) completedDurations.stream().mapToInt(Integer::intValue).average().orElseThrow();
        }

        return availabilityRepository.findByDoctorIdAndActiveTrue(doctorId).stream()
                .filter(a -> a.toDayOfWeek() == date.getDayOfWeek())
                .findFirst()
                .map(a -> a.getSlotMinutes() * 60)
                .orElse(properties.queue().defaultSlotMinutes() * 60);
    }
}
