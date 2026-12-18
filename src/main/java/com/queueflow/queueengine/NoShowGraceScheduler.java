package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * A patient who was called but hadn't checked in gets a grace period (default 5 min,
 * {@code queueflow.queue.no-show-grace-minutes}) before being auto-skipped so the queue
 * keeps moving instead of stalling on one absent patient.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NoShowGraceScheduler {

    private final QueueEntryRepository queueEntryRepository;
    private final QueueService queueService;
    private final QueueflowProperties properties;

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void checkGracePeriods() {
        List<QueueEntry> waitingOnCheckIn =
                queueEntryRepository.findByCalledAtIsNotNullAndArrivedAtIsNullAndStatus(QueueStatus.BOOKED);

        int graceSeconds = properties.queue().noShowGraceMinutes() * 60;
        Instant now = Instant.now();

        for (QueueEntry entry : waitingOnCheckIn) {
            if (entry.getCalledAt().plusSeconds(graceSeconds).isBefore(now)) {
                queueService.markNoShow(entry.getId());
                try {
                    queueService.callNext(entry.getDoctorId());
                } catch (IllegalStateException noOneLeft) {
                    log.debug("No further pending patients for doctor {} after no-show", entry.getDoctorId());
                }
            }
        }
    }
}
