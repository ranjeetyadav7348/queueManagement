package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * A patient who was called but hadn't checked in gets a grace period (default 5 min,
 * {@code queueflow.queue.no-show-grace-minutes}) before being auto-skipped so the queue
 * keeps moving instead of stalling on one absent patient.
 *
 * Loops every active tenant explicitly (see SlotGenerationService for why) since
 * row-level security scopes each query to one tenant at a time.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NoShowGraceScheduler {

    private final QueueEntryRepository queueEntryRepository;
    private final QueueService queueService;
    private final QueueflowProperties properties;
    private final TenantService tenantService;

    @Scheduled(fixedDelay = 60_000)
    @SchedulerLock(name = "no-show-grace-check", lockAtMostFor = "2m", lockAtLeastFor = "10s")
    public void checkGracePeriods() {
        for (Long tenantId : tenantService.listActiveTenantIds()) {
            TenantContext.setTenantId(tenantId);
            try {
                checkGracePeriodsForCurrentTenant();
            } finally {
                TenantContext.clear();
            }
        }
    }

    // Not @Transactional itself (self-invocation from checkGracePeriods wouldn't honor it
    // anyway) - each queueService call below is transactional on its own.
    void checkGracePeriodsForCurrentTenant() {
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
