package com.queueflow.notification;

import com.queueflow.tenant.TenantContext;
import com.queueflow.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every 10 minutes, asks patients whose slot has ended "did you attend? Yes/No". */
@Component
@RequiredArgsConstructor
@Slf4j
public class AttendancePromptScheduler {

    private final AttendanceService attendanceService;
    private final TenantService tenantService;

    @Scheduled(cron = "0 5/10 * * * *") // :05, :15, :25 ... offset from the slot-reminder run
    @SchedulerLock(name = "attendance-prompts", lockAtMostFor = "9m", lockAtLeastFor = "30s")
    public void run() {
        log.info("Attendance prompt run started");
        for (Long tenantId : tenantService.listActiveTenantIds()) {
            TenantContext.setTenantId(tenantId);
            try {
                attendanceService.sendPatientPrompts();
            } catch (RuntimeException e) {
                log.error("Attendance prompt run failed for tenant {}", tenantId, e);
            } finally {
                TenantContext.clear();
            }
        }
        log.info("Attendance prompt run finished");
    }
}
