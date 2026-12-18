-- Phase 1: single-tenant core schema. tenant_id columns + Tenant table arrive in Phase 2's migration.

CREATE TABLE doctor (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(120) NOT NULL,
    department      VARCHAR(120),
    phone_number    VARCHAR(20) UNIQUE,
    password_hash   VARCHAR(255),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE doctor_availability (
    id              BIGSERIAL PRIMARY KEY,
    doctor_id       BIGINT NOT NULL REFERENCES doctor(id) ON DELETE CASCADE,
    day_of_week     SMALLINT NOT NULL CHECK (day_of_week BETWEEN 0 AND 6), -- 0=Monday .. 6=Sunday
    start_time      TIME NOT NULL,
    end_time        TIME NOT NULL,
    slot_minutes    SMALLINT NOT NULL DEFAULT 10 CHECK (slot_minutes > 0),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_availability_window CHECK (end_time > start_time)
);

CREATE INDEX idx_doctor_availability_doctor ON doctor_availability(doctor_id);

CREATE TABLE slot (
    id              BIGSERIAL PRIMARY KEY,
    doctor_id       BIGINT NOT NULL REFERENCES doctor(id) ON DELETE CASCADE,
    slot_date       DATE NOT NULL,
    start_time      TIME NOT NULL,
    end_time        TIME NOT NULL,
    capacity        SMALLINT NOT NULL DEFAULT 1,
    booked_count    SMALLINT NOT NULL DEFAULT 0,
    UNIQUE (doctor_id, slot_date, start_time)
);

CREATE INDEX idx_slot_doctor_date ON slot(doctor_id, slot_date);

CREATE TABLE patient (
    id              BIGSERIAL PRIMARY KEY,
    phone_number    VARCHAR(20) NOT NULL UNIQUE,
    name            VARCHAR(120) NOT NULL,
    age             SMALLINT NOT NULL CHECK (age > 0 AND age < 130),
    sex             VARCHAR(20) NOT NULL,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'en',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE queue_entry (
    id              BIGSERIAL PRIMARY KEY,
    doctor_id       BIGINT NOT NULL REFERENCES doctor(id),
    patient_id      BIGINT NOT NULL REFERENCES patient(id),
    slot_id         BIGINT NOT NULL REFERENCES slot(id),
    queue_number    INTEGER NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
    booked_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    arrived_at      TIMESTAMPTZ,
    called_at       TIMESTAMPTZ,
    completed_at    TIMESTAMPTZ,
    consult_duration_seconds INTEGER,
    CONSTRAINT chk_queue_status CHECK (status IN
        ('BOOKED','ARRIVED','IN_CONSULT','DONE','NO_SHOW','SKIPPED','CANCELLED'))
);

CREATE INDEX idx_queue_entry_doctor_slot_date ON queue_entry(doctor_id, slot_id);
CREATE UNIQUE INDEX uq_queue_entry_doctor_day_number
    ON queue_entry(doctor_id, slot_id, queue_number);

CREATE TABLE notification_log (
    id              BIGSERIAL PRIMARY KEY,
    queue_entry_id  BIGINT NOT NULL REFERENCES queue_entry(id) ON DELETE CASCADE,
    type            VARCHAR(20) NOT NULL CHECK (type IN ('T30','T20','CALLED','NO_SHOW_WARNING')),
    sent_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    delivery_status VARCHAR(20) NOT NULL DEFAULT 'SENT'
);

CREATE INDEX idx_notification_log_queue_entry ON notification_log(queue_entry_id);
