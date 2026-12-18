# QueueFlow

WhatsApp-driven, multi-tenant clinic queue management backend. See the published PRD for
the product spec and [`PHASES.md`](PHASES.md) for the implementation checklist this code
follows.

## Stack

Java 17, Spring Boot 3.3, PostgreSQL with row-level security (Flyway-migrated), Redis
(conversation sessions), Meta WhatsApp Cloud API — one WhatsApp number per clinic.

## Run it locally

```bash
cp .env.example .env        # fill in WhatsApp credentials once you have a test number
docker compose up --build   # postgres + redis + app on :8080
```

Without Docker: start Postgres and Redis yourself, export the vars in `.env.example`, then:

```bash
./mvnw spring-boot:run
```

### Exposing the webhook for Meta during local dev

Meta needs a public HTTPS URL to call. Use `ngrok http 8080` (or similar) and point your
WhatsApp app's webhook at `https://<ngrok-id>.ngrok.app/webhook/whatsapp`, verify token =
whatever you set as `WHATSAPP_VERIFY_TOKEN`.

## How tenant isolation actually works

Every tenant-scoped table (`doctor`, `doctor_availability`, `slot`, `patient`,
`queue_entry`, `notification_log`) has `FORCE ROW LEVEL SECURITY` enabled
(`V2__multi_tenant.sql`). The enforcement point is `TenantAwareDataSource`
(`config/TenantAwareDataSource.java`): every JDBC connection checkout gets stamped with
the current request's tenant id as a Postgres session variable (`app.tenant_id`), read
from `TenantContext` (a per-request ThreadLocal). Postgres then silently filters every
query and rejects any insert/update whose `tenant_id` doesn't match — **application
queries don't need to add tenant filters themselves**, which is the whole point of doing
it this way.

`TenantContext` gets populated from two places:
- **WhatsApp webhook** (`WhatsAppWebhookController`) — resolves the tenant from the
  inbound message's `phone_number_id`, since each clinic has its own WhatsApp number.
- **Doctor/admin API calls** (`JwtAuthFilter`) — resolves it from the `tenantId` claim in
  the doctor's JWT.

Both clear `TenantContext` in a `finally` block — this is load-bearing, not tidiness.
Tomcat reuses worker threads across requests; forgetting to clear would leak one tenant's
context into an unrelated later request on the same thread.

One narrow, deliberate exception: logging in has to find a doctor by phone number before
their tenant is known at all. `AuthController` runs that one lookup through
`TenantContext.runWithBypass(...)`, which a dedicated `auth_bypass_doctor` policy on the
`doctor` table allows for `SELECT` only. Nothing else gets this bypass.

Background jobs (`SlotGenerationService`, `NoShowGraceScheduler`) don't get a tenant from
a request — they loop every active tenant explicitly, setting `TenantContext` per
iteration, because a single query literally cannot see across tenants under this design.

## Bootstrapping a clinic (no platform-admin login exists yet)

`POST /api/platform/tenants` creates a `Tenant` **and** its first doctor account together,
guarded by a shared secret header rather than a real login — there's no platform-admin
user table yet (that's real scope, not an oversight; see `PHASES.md`).
**Lock this down (or put it behind a VPN/IP allowlist) before this is anything but you
running it yourself.**

```bash
curl -X POST localhost:8080/api/platform/tenants \
  -H "Content-Type: application/json" \
  -H "X-Platform-Admin-Secret: dev-only-platform-secret-change-me" \
  -d '{
    "tenantName": "Sunrise Clinic",
    "whatsappPhoneNumberId": "109876543210",
    "firstDoctorName": "Dr. Mehta",
    "firstDoctorDepartment": "General Medicine",
    "firstDoctorPhoneNumber": "+919999999999",
    "firstDoctorPassword": "changeme123"
  }'
```

Then that doctor logs in and uses the token (which carries their `tenantId`) on every
other `/api/**` call:

```bash
curl -X POST localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"+919999999999","password":"changeme123"}'

TOKEN=...   # from the response

curl -X POST localhost:8080/api/doctors/1/availability \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"dayOfWeek":"MONDAY","startTime":"09:00:00","endTime":"13:00:00","slotMinutes":10}'

curl -X POST "localhost:8080/api/slots/generate?from=2026-12-18&toExclusive=2027-01-01" \
  -H "Authorization: Bearer $TOKEN"

curl "localhost:8080/api/reports/daily" -H "Authorization: Bearer $TOKEN"
```

Adding a second clinic is the same `POST /api/platform/tenants` call again with a
different `whatsappPhoneNumberId` — row-level security is what actually keeps its data
separate from the first, not anything in the application code path.

## What's implemented vs. what's a stub

| Area | Status |
|---|---|
| WhatsApp webhook (verify + signed inbound, tenant-routed by phone_number_id) | Implemented |
| Conversation state machine (EN/HI/Tamil) | Implemented, tenant-scoped per phone number (see live-verification notes below for why that scoping matters) |
| Doctor self-serve scheduling → slot generation | Implemented (nightly job loops all tenants + manual per-tenant trigger) |
| Booking, queue numbering | Implemented |
| Live wait estimate, recalibrated from actual consult times | Implemented |
| T-30 / T-20 reminders | Implemented — **but `sendTemplateMessage` needs a Meta-approved template named `queue_wait_reminder` before this actually delivers anything in production** (see PRD §9) |
| No-show grace period + auto-skip | Implemented, 5 min default |
| Cancel / reschedule via WhatsApp | Implemented — reply `cancel` or `reschedule` after a confirmed booking |
| Multi-tenant isolation (Postgres RLS) | Implemented — see "How tenant isolation actually works" above |
| Platform admin (tenant onboarding) | Implemented, secret-header-guarded — **no real login, replace before this is more than you running it** |
| Clinic admin console | **REST APIs only** (`DoctorController`, `QueueController`, `GET /api/reports/daily`); no frontend was built for any console |
| Per-tenant WhatsApp number | Implemented — `tenant.whatsapp_phone_number_id` / `whatsapp_access_token`, falls back to the platform default in `application.yml` if a tenant hasn't set its own |
| Walk-in merge | Implemented — `POST /api/queue/doctors/{id}/walk-in`, same queue/numbering as WhatsApp bookings |
| Priority lanes | Implemented — `POST /api/queue/entries/{id}/priority`; ranks by `(priority desc, queueNumber asc)` everywhere wait/calling order is computed, never by renumbering |
| Consult-fee collection (UPI link) | Implemented — `PATCH /api/doctors/{id}/consult-fee`, `PATCH /api/tenant/upi-vpa`, `POST /api/queue/entries/{id}/mark-paid`. No PSP webhook/reconciliation — a link plus a front-desk-confirmed paid flag, nothing more |
| Post-visit delivery (prescription/next-appointment) | Implemented — `POST /api/queue/entries/{id}/post-visit`. `documentUrl` must already be a publicly fetchable link; there's no file upload endpoint |
| No-show prediction (morning nudge) | Implemented — `MorningConfirmationScheduler`, 07:00 daily, nudges only patients with prior no-shows |
| Clinic analytics dashboard | Implemented — `GET /api/reports/analytics?from&to`: no-show rate, avg wait, and peak hour/day-of-week per doctor |
| Multi-branch patient identity | Implemented, deliberately scoped down — `GET /api/platform/patients/{phone}` tells the *platform operator* which tenants a phone number has been seen at; it does not merge patient records or let one clinic see another's data |
| Clustered scheduled jobs | Implemented — [ShedLock](https://github.com/lukas-krecan/ShedLock) on all three `@Scheduled` jobs, so running more than one app instance won't duplicate slot generation / no-show skips / morning nudges |
| SMS fallback | **Not built, by decision** — WhatsApp-only is the product; see `PHASES.md` Phase 4 |
| Billing/subscription plans | **Not built, decision only** — flat monthly fee per tenant recommended; see `PHASES.md` Phase 4 for the reasoning. No payment collection integration |

## Testing

```bash
./mvnw test
```

26 unit tests, all passing — signature verification, webhook payload parsing, wait
estimate math, slot generation (including a regression test for a real infinite-loop bug,
see below), `TenantContext`'s bypass-scoping, and that `Doctor`'s password hash never
serializes into JSON. None of them need Postgres/Redis running.

### This has been run live, not just unit-tested

Against a real PostgreSQL 18 + Redis (no Docker — Docker Desktop was broken in the
environment this was built in, so it ran against a locally-installed Postgres and a
portable Redis binary instead; `docker compose up` should work identically once Docker is
available). The full flow was exercised through the actual HTTP endpoints: onboard two
tenants, log in as each tenant's doctor, set availability, generate slots, drive a patient
through the entire WhatsApp conversation via simulated webhook POSTs language → name → age
→ sex → contact → doctor → slot, land a real `queue_entry` row, and confirm the outbound
send actually reached `https://graph.facebook.com` (401, as expected with a dummy token —
proving the call fires, which matters because of bug #1 below).

That live run caught three real bugs unit tests had missed entirely, now fixed and
regression-tested:

1. **Every patient-facing WhatsApp message was a silent no-op.** `WhatsAppClient`'s send
   methods returned `Mono<Void>`; `ConversationEngine` never subscribed to them. An
   unsubscribed `Mono` never runs. Only `ReminderEngine` (which did call `.subscribe()`)
   ever actually sent anything. Fixed by making the send methods `void` and subscribing
   internally — there was never a reason for callers to compose on the reactive chain.
2. **Slot generation could infinite-loop and OOM the JVM.** The per-day slot loop advanced
   a `LocalTime` cursor with `.plusMinutes()`. `LocalTime` wraps at midnight, so an
   availability window ending near midnight (e.g. `23:50`) made the cursor wrap to `00:00`,
   which always compares as "still before" the end time — unbounded `Slot` object creation
   until the heap gave out. Fixed by computing the slot count from
   `Duration.between(start, end)` instead of a wrapping cursor.
3. **`GET /api/doctors` leaked the bcrypt password hash** to any authenticated doctor in
   the tenant — the controller serialized the JPA entity directly. Fixed with `@JsonIgnore`.

Cross-tenant isolation was also verified two ways, not just asserted: directly via SQL
with the `app.tenant_id` session GUC set to each tenant in turn (tenant 2's session saw
zero of tenant 1's `queue_entry` rows despite them existing in the same table), and
through the actual REST API logged in as each tenant's doctor (tenant 2's doctor got `[]`
back from `GET /api/queue?doctorId=1`, tenant 1's own doctor ID).

What's still *not* covered: this was manual, scripted verification in one session, not an
automated integration test. Writing it as a Testcontainers-based test (spin up Postgres +
Redis, run the same sequence, assert on the results) is the natural next step before
trusting this further — the three bugs above are exactly the kind of thing that pure unit
tests with mocks don't catch, and a real integration test would.

### Phase 3 live run found two more bugs — both structural, both fixed

Building and live-testing walk-in merge, priority lanes, consult-fee collection,
post-visit delivery, and analytics surfaced two bugs that no amount of mocked unit
testing would have caught, since both are about how Postgres and Spring's transaction
machinery actually behave under this app's specific setup:

4. **A migration's own data backfill got silently filtered to zero rows by the very
   row-level security it needed to work around**, then failed loudly when the following
   `SET NOT NULL` found the column still full of nulls. `FORCE ROW LEVEL SECURITY` applies
   to the table-owning *role*, not to which Java `DataSource` object issues the query — so
   swapping in an unwrapped `DataSource` for Flyway (the first fix attempted) changed
   nothing. The real fix: migrations now run with their own, more-privileged credentials
   (`DB_MIGRATOR_USER`/`DB_MIGRATOR_PASSWORD`, defaulting to the app's own when unset) — a
   real deployment should use a role with just `BYPASSRLS`, not a full superuser.
5. **Every reminder/notification write silently lost its generated ID and never
   persisted** — confirmed live by adding diagnostic logging and watching
   `existsById(null)` throw, after the code had already logged "saved" with no exception.
   `ReminderEngine`'s `@TransactionalEventListener(AFTER_COMMIT)` was firing synchronously
   *nested inside* the triggering transaction's own `commit()` call — new writes started
   from there landed in a half-torn-down resource state where Hibernate's `IDENTITY` key
   generation came back null. Fixed by making the listener `@Async`, which in turn meant
   `QueueStatusChangedEvent` had to start carrying `tenantId` explicitly, since
   `TenantContext` (a `ThreadLocal`) starts empty on the fresh thread `@Async` runs on.

Full writeup of both, including exactly how they were diagnosed, is in `PHASES.md`'s
Phase 3 section. One more thing was found and **deliberately left unfixed, flagged**:
sending two WhatsApp messages for the same phone number without waiting for a reply can
race on the Redis conversation session and silently skip a step — see `PHASES.md` for why
and what the real fix would be (a per-phone-number lock around the session read-modify-write).

### Phase 4 live run found two more bugs — one a repeat of Phase 3's lesson, one entirely new

7. **ShedLock was completely non-functional on first deploy** — `permission denied for
   table shedlock` on every scheduled tick. Same root cause as Phase 3's bug #4, showing
   up again in a new place: migrations now run as a more-privileged role than the app, so
   every table a migration creates belongs to *that* role with zero grants to the app's
   own. Fixed with a new migration granting the app role explicit privileges on the two
   tables Phase 4 added (`shedlock`, `patient_identity`), parameterized via a Flyway
   placeholder rather than hardcoding the role name.
8. **The same phone number texting two different clinics on the platform collided into
   one conversation** — confirmed live: a reply sent to clinic B got silently processed
   as an answer inside clinic A's still-in-progress booking. `ConversationSessionStore`'s
   Redis key was scoped by phone number alone, with no tenant in it at all. This is the
   one bug in the whole project that had nothing to do with Postgres, RLS, or
   transactions — proof that "the database is tenant-isolated" doesn't automatically mean
   the rest of the system is. Fixed by scoping the key with `TenantContext`'s tenantId;
   regression-tested in `ConversationSessionStoreTest`, and re-verified live by replaying
   the exact same two-clinic-one-phone-number scenario and confirming the sessions now
   stay fully independent.

Full writeup, including the exact repro and verification steps for both, is in
`PHASES.md`'s Phase 4 section.
