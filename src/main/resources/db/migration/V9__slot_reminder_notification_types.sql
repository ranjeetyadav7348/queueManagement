-- Clock-based slot reminders (SlotReminderService) get their own log types so they are not
-- suppressed by the older queue-movement reminders that share T30/T20.
ALTER TABLE notification_log DROP CONSTRAINT notification_log_type_check;
ALTER TABLE notification_log ADD CONSTRAINT notification_log_type_check
    CHECK (type IN ('T30', 'T20', 'CALLED', 'NO_SHOW_WARNING', 'CONFIRMATION_NUDGE', 'SLOT_T30', 'SLOT_T20'));
