-- "Did you attend?" prompts sent to patients after their slot ends (AttendanceService).
ALTER TABLE notification_log DROP CONSTRAINT notification_log_type_check;
ALTER TABLE notification_log ADD CONSTRAINT notification_log_type_check
    CHECK (type IN ('T30', 'T20', 'CALLED', 'NO_SHOW_WARNING', 'CONFIRMATION_NUDGE',
                    'SLOT_T30', 'SLOT_T20', 'ATTEND_ASK'));
