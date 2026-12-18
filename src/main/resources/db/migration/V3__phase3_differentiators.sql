-- Phase 3: walk-in merge, priority lanes, consult-fee collection, no-show prediction,
-- analytics. The schema change with the widest blast radius is queue_entry gaining its
-- own visit_date: a walk-in has no pre-booked Slot, so slot_id has to become optional,
-- and every query that used to join through slot to find "today's entries for this
-- doctor" now reads visit_date directly instead.

ALTER TABLE queue_entry ADD COLUMN visit_date DATE;
UPDATE queue_entry qe SET visit_date = s.slot_date FROM slot s WHERE s.id = qe.slot_id;
ALTER TABLE queue_entry ALTER COLUMN visit_date SET NOT NULL;
ALTER TABLE queue_entry ALTER COLUMN slot_id DROP NOT NULL;

DROP INDEX idx_queue_entry_doctor_slot_date;
CREATE INDEX idx_queue_entry_doctor_visit_date ON queue_entry(doctor_id, visit_date);

DROP INDEX uq_queue_entry_doctor_day_number;
CREATE UNIQUE INDEX uq_queue_entry_doctor_day_number ON queue_entry(doctor_id, visit_date, queue_number);

ALTER TABLE queue_entry ADD COLUMN source VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP'
    CHECK (source IN ('WHATSAPP', 'WALK_IN'));

-- Priority lane: a flagged patient is called ahead of non-priority patients, but the
-- original queue_number is untouched - it's still the honest booking-order record, and
-- WaitEstimateService ranks by (priority desc, queue_number asc) rather than renumbering
-- anyone, so the jump is explainable ("senior citizen priority") instead of looking random.
ALTER TABLE queue_entry ADD COLUMN priority BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE queue_entry ADD COLUMN priority_reason VARCHAR(40);

-- Consult-fee collection: a UPI link at booking time, a front-desk-confirmed paid status.
-- No PSP webhook/verification here - this is "send a link, let front desk mark it paid,"
-- not a reconciled payments system.
ALTER TABLE queue_entry ADD COLUMN payment_status VARCHAR(20) NOT NULL DEFAULT 'NOT_REQUIRED'
    CHECK (payment_status IN ('NOT_REQUIRED', 'PENDING', 'PAID'));
ALTER TABLE queue_entry ADD COLUMN consult_fee_paise BIGINT;

ALTER TABLE doctor ADD COLUMN consult_fee_paise BIGINT;
ALTER TABLE tenant ADD COLUMN upi_vpa VARCHAR(100);

-- No-show prediction's morning nudge is a new proactive template type, same constraint
-- shape as the T30/T20 reminders.
ALTER TABLE notification_log DROP CONSTRAINT notification_log_type_check;
ALTER TABLE notification_log ADD CONSTRAINT notification_log_type_check
    CHECK (type IN ('T30', 'T20', 'CALLED', 'NO_SHOW_WARNING', 'CONFIRMATION_NUDGE'));
