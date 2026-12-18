package com.queueflow.scheduling;

import com.queueflow.doctor.DoctorAvailability;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Materializes {@link Slot} rows from each doctor's recurring {@link DoctorAvailability}.
 * Runs nightly for a rolling window, and can be triggered on demand (e.g. right after a
 * doctor edits their availability) so slots are never missing for the next few days.
 *
 * Row-level security scopes every query to whatever tenant {@code app.tenant_id} is set
 * to, so a background job touching every clinic has to loop tenants explicitly and set
 * {@link TenantContext} for each - there's no single query that sees across all of them.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SlotGenerationService {

    private static final int ROLLING_WINDOW_DAYS = 14;

    private final DoctorAvailabilityRepository availabilityRepository;
    private final SlotRepository slotRepository;
    private final TenantService tenantService;

    @Scheduled(cron = "0 0 1 * * *") // 01:00 every day
    @SchedulerLock(name = "slot-generation-rolling-window", lockAtMostFor = "55m", lockAtLeastFor = "1m")
    public void generateRollingWindow() {
        LocalDate today = LocalDate.now();
        LocalDate toExclusive = today.plusDays(ROLLING_WINDOW_DAYS);
        for (Long tenantId : tenantService.listActiveTenantIds()) {
            TenantContext.setTenantId(tenantId);
            try {
                generateForRange(today, toExclusive);
            } finally {
                TenantContext.clear();
            }
        }
    }

    /**
     * Operates within whatever tenant is already current - call this with TenantContext set.
     * The {@code @Transactional} only takes effect when called externally (e.g. SlotController) -
     * self-invocation from generateRollingWindow's loop bypasses the proxy, which is fine here
     * since slot creation is idempotent (existsByDoctorIdAndSlotDate guards re-runs either way).
     */
    @Transactional
    public void generateForRange(LocalDate from, LocalDate toExclusive) {
        List<DoctorAvailability> allAvailability = availabilityRepository.findByActiveTrue();
        int created = 0;
        for (LocalDate date = from; date.isBefore(toExclusive); date = date.plusDays(1)) {
            for (DoctorAvailability availability : allAvailability) {
                if (availability.toDayOfWeek() != date.getDayOfWeek()) {
                    continue;
                }
                created += generateSlotsForDoctorDay(availability, date);
            }
        }
        log.info("Slot generation produced {} new slots for range {} - {}", created, from, toExclusive);
    }

    private int generateSlotsForDoctorDay(DoctorAvailability availability, LocalDate date) {
        if (slotRepository.existsByDoctorIdAndSlotDate(availability.getDoctorId(), date)) {
            return 0; // already materialized for this doctor/day
        }
        // Slot count from total minutes, not a LocalTime cursor: LocalTime wraps at
        // midnight, so a cursor that lands exactly on/near endTime (e.g. 23:50) would
        // wrap to 00:00 on the next +slotMinutes step and compare as "still before
        // endTime" forever - an infinite loop that OOMs the JVM generating slots.
        long totalMinutes = java.time.Duration.between(availability.getStartTime(), availability.getEndTime()).toMinutes();
        int slotCount = (int) (totalMinutes / availability.getSlotMinutes());

        List<Slot> slots = new ArrayList<>(slotCount);
        for (int i = 0; i < slotCount; i++) {
            LocalTime start = availability.getStartTime().plusMinutes((long) i * availability.getSlotMinutes());
            LocalTime end = start.plusMinutes(availability.getSlotMinutes());
            Slot slot = new Slot(availability.getDoctorId(), date, start, end, (short) 1);
            slot.setTenantId(availability.getTenantId());
            slots.add(slot);
        }
        slotRepository.saveAll(slots);
        return slots.size();
    }
}
