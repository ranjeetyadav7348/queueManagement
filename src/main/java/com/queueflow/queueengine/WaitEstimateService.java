package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * The estimate that actually matters to a waiting patient: how many people are still
 * ahead of them, multiplied by how long this doctor is <em>actually</em> taking per
 * patient today - not the slot length printed on the schedule.
 *
 * "Ahead" respects priority lanes: a flagged patient (senior citizen, emergency) ranks
 * by (priority desc, queueNumber asc) rather than queueNumber alone, so being called
 * ahead of someone is the queue honoring a declared reason, not an unexplained jump -
 * see QueueEntry.priority.
 */
@Service
@RequiredArgsConstructor
public class WaitEstimateService {

    private final QueueEntryRepository queueEntryRepository;
    private final DoctorAvailabilityRepository availabilityRepository;
    private final QueueflowProperties properties;

    public record Estimate(int patientsAhead, int estimatedWaitMinutes) {}

    public Estimate estimateFor(QueueEntry entry) {
        List<QueueEntry> dayEntries =
                queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(entry.getDoctorId(), entry.getVisitDate());

        int patientsAhead = (int) dayEntries.stream()
                .filter(e -> e.getStatus().isPending() || e.getStatus() == QueueStatus.IN_CONSULT)
                .filter(e -> isRankedAhead(e, entry))
                .count();

        int avgConsultSeconds = averageConsultSeconds(dayEntries, entry.getDoctorId(), entry.getVisitDate());
        int estimatedWaitMinutes = Math.round(patientsAhead * avgConsultSeconds / 60f);
        return new Estimate(patientsAhead, estimatedWaitMinutes);
    }

    private boolean isRankedAhead(QueueEntry candidate, QueueEntry target) {
        if (candidate.getId() != null && candidate.getId().equals(target.getId())) {
            return false;
        }
        int candidateTier = candidate.isPriority() ? 0 : 1;
        int targetTier = target.isPriority() ? 0 : 1;
        if (candidateTier != targetTier) {
            return candidateTier < targetTier;
        }
        return candidate.getQueueNumber() < target.getQueueNumber();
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
