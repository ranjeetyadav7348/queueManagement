-- Why a patient didn't turn up, as told by the patient on WhatsApp when they answer "No" to
-- "did you visit?". Free text or one of the preset reasons (stored as readable English).
ALTER TABLE queue_entry ADD COLUMN no_show_reason VARCHAR(200);
