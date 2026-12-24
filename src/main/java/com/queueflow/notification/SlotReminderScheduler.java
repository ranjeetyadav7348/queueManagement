package com.queueflow.notification;

import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every 5 minutes (so the 15-minute mark is never missed), sends the ~30 / ~15 minute "your slot is coming up" reminders. */
@Component
@RequiredArgsConstructor
@Slf4j
public class SlotReminderScheduler {

    private final SlotReminderService reminderService;
    private final TenantService tenantService;

    @Scheduled(cron = "0 */5 * * * *")
    @SchedulerLock(name = "slot-reminders", lockAtMostFor = "4m", lockAtLeastFor = "30s")
    public void run() {
        log.info("Slot reminder run started");
        for (Long tenantId : tenantService.listActiveTenantIds()) {
            TenantContext.setTenantId(tenantId);
            try {
                reminderService.sendDueRemindersForToday();
            } catch (RuntimeException e) {
                log.error("Slot reminder run failed for tenant {}", tenantId, e);
            } finally {
                TenantContext.clear();
            }
        }
        log.info("Slot reminder run finished");
    }
}
