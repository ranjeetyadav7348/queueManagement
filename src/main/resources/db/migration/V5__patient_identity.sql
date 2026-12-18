-- Multi-branch patient history (PRD §6, Phase 4), scoped down to what's safe without
-- breaking Phase 2's tenant-isolation guarantee. Tenant A must never see tenant B's
-- patient records - that's proven live (see PHASES.md Phase 2). So this does NOT merge
-- Patient rows across tenants or let one clinic read another's patient data. It only
-- tracks, platform-wide, which phone numbers have been seen at which tenants - enough for
-- the platform operator to answer "has this person used QueueFlow before, anywhere?"
-- without handing that answer to a clinic that has no business seeing it.
--
-- No RLS: this is platform-operational data (like `tenant`), reached only through
-- PlatformAdminController's secret-header guard, never through a clinic-scoped query.
CREATE TABLE patient_identity (
    id              BIGSERIAL PRIMARY KEY,
    phone_number    VARCHAR(20) NOT NULL,
    tenant_id       BIGINT NOT NULL REFERENCES tenant(id),
    first_seen_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (phone_number, tenant_id)
);

CREATE INDEX idx_patient_identity_phone ON patient_identity(phone_number);
