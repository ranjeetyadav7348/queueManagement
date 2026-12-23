-- A doctor row flagged admin gets the all-doctors report menu on WhatsApp.
ALTER TABLE doctor ADD COLUMN admin BOOLEAN NOT NULL DEFAULT FALSE;
