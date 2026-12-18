package com.queueflow.queueengine;

import java.time.LocalDate;

/**
 * Published whenever a {@link QueueEntry} changes status. Listeners recompute wait
 * estimates for everyone still pending behind it and decide whether a reminder threshold
 * was just crossed (see {@code ReminderEngine}).
 *
 * Carries tenantId explicitly rather than leaving listeners to read it from
 * {@code TenantContext}: {@code ReminderEngine}'s handler is {@code @Async}, running on a
 * fresh thread where that ThreadLocal starts empty. The event is the only thing that
 * reliably crosses the thread boundary, so it has to carry what the listener needs.
 */
public record QueueStatusChangedEvent(Long tenantId, Long doctorId, LocalDate date, Long changedQueueEntryId) {
}
