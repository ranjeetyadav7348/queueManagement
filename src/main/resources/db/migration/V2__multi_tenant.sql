-- Phase 2: multi-tenant. One WhatsApp number per clinic (see PRD §11 decision log in
-- PHASES.md) - whatsapp_phone_number_id is how an inbound webhook is routed to a tenant.
--
-- Isolation is enforced by Postgres row-level security, not just application code: every
-- tenant-scoped table gets tenant_id + a policy keyed off the `app.tenant_id` session GUC
-- that TenantAwareDataSource stamps on every connection checkout. FORCE ROW LEVEL SECURITY
-- means this applies even to the table-owning role the app connects as - there is no
-- "trusted" connection that skips it, with one narrow exception (auth_bypass_doctor below).

CREATE TABLE tenant (
    id                          BIGSERIAL PRIMARY KEY,
    name                        VARCHAR(160) NOT NULL,
    whatsapp_phone_number_id   VARCHAR(64) NOT NULL UNIQUE,
    whatsapp_access_token      VARCHAR(512),
    locale_default              VARCHAR(10) NOT NULL DEFAULT 'en',
    plan                        VARCHAR(40) NOT NULL DEFAULT 'trial',
    active                      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- doctor ----------------------------------------------------------------
-- Safe to add straight to NOT NULL: these tables are empty in every environment this
-- migration has run against so far. If you're applying this against a live Phase-1
-- deployment with real rows, backfill tenant_id before the SET NOT NULL below.
ALTER TABLE doctor ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE doctor ALTER COLUMN tenant_id SET NOT NULL;
CREATE INDEX idx_doctor_tenant ON doctor(tenant_id);

ALTER TABLE doctor ENABLE ROW LEVEL SECURITY;
ALTER TABLE doctor FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_doctor ON doctor
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);
-- Narrow carve-out: logging in by phone number has to find the doctor before their tenant
-- is known. AuthController is the only caller that sets app.bypass_tenant_check.
CREATE POLICY auth_bypass_doctor ON doctor FOR SELECT
    USING (current_setting('app.bypass_tenant_check', true) = 'on');

-- doctor_availability -----------------------------------------------------
ALTER TABLE doctor_availability ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE doctor_availability ALTER COLUMN tenant_id SET NOT NULL;
CREATE INDEX idx_doctor_availability_tenant ON doctor_availability(tenant_id);

ALTER TABLE doctor_availability ENABLE ROW LEVEL SECURITY;
ALTER TABLE doctor_availability FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_doctor_availability ON doctor_availability
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);

-- slot ----------------------------------------------------------------
ALTER TABLE slot ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE slot ALTER COLUMN tenant_id SET NOT NULL;
CREATE INDEX idx_slot_tenant ON slot(tenant_id);

ALTER TABLE slot ENABLE ROW LEVEL SECURITY;
ALTER TABLE slot FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_slot ON slot
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);

-- patient ---------------------------------------------------------------
-- Phase 2 scopes a patient record to the tenant they registered with - PRD Phase 4's
-- "multi-branch patient history" (same phone number followed across tenants) is a
-- deliberate later step, not this one.
ALTER TABLE patient DROP CONSTRAINT patient_phone_number_key;
ALTER TABLE patient ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE patient ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE patient ADD CONSTRAINT uq_patient_tenant_phone UNIQUE (tenant_id, phone_number);
CREATE INDEX idx_patient_tenant ON patient(tenant_id);

ALTER TABLE patient ENABLE ROW LEVEL SECURITY;
ALTER TABLE patient FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_patient ON patient
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);

-- queue_entry -------------------------------------------------------------
ALTER TABLE queue_entry ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE queue_entry ALTER COLUMN tenant_id SET NOT NULL;
CREATE INDEX idx_queue_entry_tenant ON queue_entry(tenant_id);

ALTER TABLE queue_entry ENABLE ROW LEVEL SECURITY;
ALTER TABLE queue_entry FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_queue_entry ON queue_entry
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);

-- notification_log ---------------------------------------------------------
ALTER TABLE notification_log ADD COLUMN tenant_id BIGINT REFERENCES tenant(id);
ALTER TABLE notification_log ALTER COLUMN tenant_id SET NOT NULL;
CREATE INDEX idx_notification_log_tenant ON notification_log(tenant_id);

ALTER TABLE notification_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE notification_log FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_notification_log ON notification_log
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);
