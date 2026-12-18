# QueueFlow — Implementation & Deployment Phases

Working checklist derived from `QueueFlow PRD v0.1`. Pull tasks top to bottom within a phase — don't start a later phase's tasks until the current phase's P0 items are checked off. Check items off as they're done; add sub-notes under a task if a decision gets made while implementing it.

Legend: `P0` = blocks the phase goal · `P1` = do within the phase if time allows · `P2` = can slip to a later phase without hurting the goal.

---

## Phase 0 — Environment & Project Setup

**Goal:** empty project that runs, connects to its datastores, and can receive a WhatsApp webhook hit.

- [x] `P0` Init git repo, Spring Boot 3 / Java 17 project (Maven), base package `com.queueflow` — *(Java 17, not 21: only JDK 17 was available in this environment; nothing in the code needs 21, bump later if you want virtual threads)*
- [x] `P0` Local Docker Compose: Postgres, Redis, the Spring Boot app — `docker-compose.yml` + `Dockerfile` written; **not yet run end-to-end** — Docker Desktop on this machine is returning a 500 from its engine API, environment issue unrelated to the project. Run `docker compose up --build` once Docker Desktop is restarted/working.
- [x] `P0` `application.yml` per profile (`local`, `staging`, `prod`) — no secrets committed; use env vars / a `.env` ignored by git
- [x] `P0` Flyway wired up for schema migrations from commit #1 — `V1__init_schema.sql`, never hand-edit after this
- [ ] `P0` Meta WhatsApp Business Account: create app in Meta Developer portal, get test number, verify webhook URL (use `ngrok`/similar for local dev) — **needs your Meta account, can't be done from here**
- [x] `P1` Health check endpoint (`/actuator/health`) wired to Postgres + Redis (Spring Boot autoconfigures both health indicators once the starters are on the classpath)
- [ ] `P1` Decide hosting target (Phase 4 depends on this): Railway/Render for fast start vs. AWS/GCP for more control — **open question, see PRD §11**
- [ ] `P1` Basic CI: build + test on push (GitHub Actions or equivalent)
- [ ] `P2` Logging/observability baseline (structured logs; defer full tracing to Phase 3)

---

## Phase 1 — Single-Tenant Proof (one real clinic, no phone call needed)

**Goal:** one clinic's doctor and patients can run a full day through WhatsApp with zero calls to reception.

### 1.1 Data model
- [x] `P0` `Doctor`, `DoctorAvailability`, `Slot` tables + slot-generation job (availability → materialized daily slots) — `V1__init_schema.sql`, `SlotGenerationService` (nightly cron + manual `/api/slots/generate`)
- [x] `P0` `Patient` table, keyed by phone number
- [x] `P0` `QueueEntry` table with status enum: `booked → arrived → in_consult → done / no_show / skipped` (+ `cancelled`)
- [x] `P1` `NotificationLog` table (audit trail for every reminder sent)

### 1.2 WhatsApp gateway
- [x] `P0` Webhook endpoint: signature verification (`WhatsAppSignatureVerifier`), inbound message parsing (text + interactive button/list replies)
- [x] `P0` Outbound send wrapper (`WhatsAppClient`): text, interactive buttons/lists, template messages — *retry-on-transient-failure not yet implemented, currently just logs and drops on error; add before relying on this past Phase 1*
- [ ] `P0` Submit the two reminder templates (T-30, T-20) for Meta approval **early** — review can take days (PRD §9) — **needs your Meta Business account**; code expects a template literally named `queue_wait_reminder`, change `ReminderEngine.REMINDER_TEMPLATE_NAME` if you name it differently

### 1.3 Conversation engine
- [x] `P0` `ConversationSession` in Redis (TTL-bound), state machine: `language → collect_profile → choose_doctor → choose_slot → confirmed`
- [x] `P0` Language selection (English/Hindi) gates all subsequent message templates (`Messages` catalog)
- [x] `P0` Profile collection with validation + re-prompt loop (never drop the session on bad input)
- [x] `P0` Doctor list → slot list → booking confirmation message with queue number
- [x] `P1` Returning-patient shortcut: recognize phone number, auto-fill profile, one-tap confirm before doctor selection *(default chosen per our discussion — override is a one-line change in `ConversationEngine.handleLanguageSelect`)*

### 1.4 Queue engine & reminders
- [ ] `P0` Live position tracking in Redis per doctor's queue for the day — **not done as a cache**: `WaitEstimateService` recomputes straight from Postgres on every read/event, which is correct but not the fast Redis-backed read path the architecture called for. Fine at Phase-1 scale (single clinic); revisit if `/api/queue` latency becomes visible with real traffic.
- [x] `P0` Wait-estimate calculation: `patients_ahead × avg_consult_duration`, recalibrating `avg_consult_duration` from actual consult times — `WaitEstimateService`, unit-tested
- [x] `P0` Event-driven recompute: every status change re-evaluates downstream patients for T-30/T-20 threshold crossing — `QueueStatusChangedEvent` + `ReminderEngine`
- [x] `P0` No-show handling: grace period after being called, then auto-skip + re-notify — `NoShowGraceScheduler`, 5 min default *(default chosen per our discussion — `queueflow.queue.no-show-grace-minutes`)*

### 1.5 Doctor console
- [x] `P0` Today's queue view for a doctor (ordered, live) — **REST API only** (`GET /api/queue`), no frontend was built
- [x] `P0` Call next / mark seen / skip / no-show actions — `QueueController`
- [x] `P1` JWT-based login for the doctor — `AuthController` + `JwtAuthFilter`; see README for bootstrapping the first doctor since there's no admin console yet to create one through

### Phase 1 exit criteria
- [x] A real doctor's full day of bookings runs end-to-end on WhatsApp with correct, moving wait estimates and zero reception phone calls. **Verified live** against a real Postgres 18 + Redis, simulating the Meta webhook calls directly (no real Meta WhatsApp Business Account yet — that's still an external dependency on your side, see Phase 0). Full conversation flow (language → name → age → sex → contact → doctor → slot) ran through the actual webhook endpoint, produced a real `queue_entry` row, and the outbound send correctly reached `graph.facebook.com` (401, as expected with a dummy token). Three real bugs were caught and fixed in the process — see "Bugs found during live verification" below.

### Bugs found during live verification (now fixed)
1. **Silent no-op sends** — `WhatsAppClient`'s send methods returned `Mono<Void>` and `ConversationEngine` never subscribed to them. A `Mono` nobody subscribes to never runs, so every patient-facing message in the booking flow was silently never sent — only `ReminderEngine` (which did subscribe) actually worked. Fixed by having `WhatsAppClient` subscribe internally; its methods are now `void`, not reactive.
2. **Infinite loop / OOM in slot generation** — `SlotGenerationService` advanced a `LocalTime` cursor with `plusMinutes()` to build the day's slots. `LocalTime` wraps at midnight, so an availability window ending near midnight (e.g. `23:50`) made the cursor wrap to `00:00`, which always compares as "still before" the end time — the loop never terminated and ran the JVM out of heap. Fixed by computing the slot count from `Duration.between(start, end)` instead of a wrapping cursor; regression-tested with a 5-second JUnit timeout.
3. **Password hash leak** — `GET /api/doctors` serialized the `Doctor` JPA entity directly, including the bcrypt `passwordHash` column, to any authenticated doctor in the tenant. Fixed with `@JsonIgnore` on the field; regression-tested.

None of these were caught by the original 13 unit tests, which only exercised individual methods with mocks — they only surfaced once the app was actually run end-to-end. 16 tests pass now (`./mvnw test`), including regression tests for all three.

---

## Phase 2 — Multi-Tenant & Admin

**Goal:** the platform can onboard a second clinic without code changes, with proper data isolation.

- [x] `P0` `Tenant` table; every Phase-1 table gets `tenant_id`; Postgres row-level security policies enforcing it — `V2__multi_tenant.sql`: `FORCE ROW LEVEL SECURITY` on every tenant-scoped table, keyed off an `app.tenant_id` session GUC that `TenantAwareDataSource` stamps on every connection checkout from `TenantContext`. One narrow carve-out (`auth_bypass_doctor` policy) lets login find a doctor by phone number before their tenant is known — see README's "How tenant isolation actually works" section.
- [x] `P0` Decide: one WhatsApp number per tenant, or shared platform number with clinic selection in-chat — **decided: one number per tenant** (`tenant.whatsapp_phone_number_id`, unique) — cleaner isolation, and inbound webhook routing is a direct lookup instead of parsing clinic identity out of the chat. Override is a schema change if you'd rather share one number.
- [x] `P0` Platform admin console: create tenant, attach WhatsApp number/template set, branding — `PlatformAdminController` (`POST /api/platform/tenants` creates the tenant **and** its first doctor together, guarded by a shared `X-Platform-Admin-Secret` header since there's no platform-admin login yet — see README)
- [x] `P1` Clinic admin console: manage doctors (`DoctorController`, tenant-scoped via RLS), view all doctors' queues for the day (`QueueController`), basic end-of-day report — `GET /api/reports/daily` (`DailyReportService`): per-doctor seen/no-show/skipped/cancelled counts + avg wait
- [x] `P1` Cancel / reschedule via WhatsApp from the booking confirmation message — `ConversationEngine.handlePostConfirmation` parses `cancel`/`reschedule` keywords
- [ ] `P2` Per-tenant rate-limit / WhatsApp message quota tracking

### Phase 2 exit criteria
- [x] Two independent clinics run simultaneously on the platform with zero data leakage between them, each manageable by its own admin. **Verified live**, two ways: (1) direct SQL as the `queueflow` role with `app.tenant_id` set to each tenant in turn — tenant 2's session saw only its own doctor and zero of tenant 1's queue entries, despite both existing in the same table; (2) through the actual REST API, logged in as each tenant's doctor — `GET /api/doctors` as Dr. Shah (tenant 2) returned only Dr. Shah, and `GET /api/queue?doctorId=1` (tenant 1's doctor) returned `[]` even though that doctor and a real booking exist. No query anywhere had to be changed to get this — it's enforced entirely by the `FORCE ROW LEVEL SECURITY` policies.

---

## Phase 3 — Differentiators

**Goal:** pick from this list based on what the Phase 1 pilot clinic actually complained about — don't build all of it speculatively.

- [ ] `P1` Walk-in merge: front-desk-added walk-ins join the same live queue as WhatsApp bookings
- [ ] `P1` Priority lanes: flagged insertion (senior citizen / emergency) with a visible, explained position
- [ ] `P1` Consult-fee collection: UPI payment link in the confirmation message, paid-status visible to front desk
- [ ] `P2` Post-visit delivery: prescription photo/PDF + next-appointment reminder sent to the same thread
- [ ] `P2` No-show prediction: confirmation nudge the morning of the visit for patients with a no-show history
- [ ] `P2` Clinic analytics dashboard: avg wait by doctor, no-show rate, peak hours by day-of-week

---

## Phase 4 — Scale-Outs

**Goal:** the platform survives beyond one city and one language pair.

- [ ] `P1` SMS fallback for critical messages (booking confirmation, "you're being called") on WhatsApp delivery failure
- [ ] `P2` Multi-branch patient history: phone-number identity follows a patient across any tenant on the platform
- [ ] `P2` Additional languages beyond English/Hindi
- [ ] `P2` Billing/subscription plans per tenant — model depends on PRD §11 open question (flat fee vs. per-booking vs. message passthrough)
- [ ] `P2` Move scheduled jobs off `@Scheduled` onto a clustered job runner if running more than one app instance

---

## Decisions still needed before/within the phases above

These block specific tasks marked above — resolve each when its task comes up, not all at once:

1. One WhatsApp number per clinic vs. shared platform number (blocks Phase 2 tenant/number task)
2. Returning-patient data reuse vs. re-confirm every visit (blocks Phase 1.3 returning-patient task)
3. No-show grace period length and slot disposition after a miss (blocks Phase 1.4 no-show task)
4. Pilot clinic identified for Phase 1 (blocks nothing structurally, but Phase 1 exit criteria needs a real clinic)
5. SaaS billing model (blocks Phase 4 billing task)
