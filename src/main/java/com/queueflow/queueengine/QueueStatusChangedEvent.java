package com.queueflow.queueengine;

import java.time.LocalDate;

/**
 * Published whenever a {@link QueueEntry} changes status. Listeners recompute wait
 * estimates for everyone still pending behind it and decide whether a reminder threshold
 * was just crossed (see {@code ReminderEngine}).
 */
public record QueueStatusChangedEvent(Long doctorId, LocalDate date, Long changedQueueEntryId) {
}
