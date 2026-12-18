# QueueFlow

WhatsApp-driven clinic queue management backend. See [`../queueflow-prd` PRD](#) (published artifact) for the product spec and [`PHASES.md`](PHASES.md) for the implementation checklist this code follows.

## Stack

Java 17, Spring Boot 3.3, PostgreSQL (Flyway-migrated), Redis (conversation sessions + live queue reads), Meta WhatsApp Cloud API.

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

## Bootstrapping the first doctor (Phase 1, no admin console yet)

`POST /api/doctors` is deliberately open with no auth right now — there's no platform
admin console until Phase 2, and someone has to be able to create the first doctor to get
a password to log in with at all. **Lock this down before deploying anywhere but local/dev.**

```bash
curl -X POST localhost:8080/api/doctors \
  -H "Content-Type: application/json" \
  -d '{"name":"Dr. Mehta","department":"General Medicine","phoneNumber":"+919999999999","password":"changeme123"}'

curl -X POST localhost:8080/api/doctors/1/availability \
  -H "Content-Type: application/json" \
  -d '{"dayOfWeek":"MONDAY","startTime":"09:00:00","endTime":"13:00:00","slotMinutes":10}'

curl -X POST "localhost:8080/api/slots/generate?from=2026-12-18&toExclusive=2027-01-01"
```

Then a doctor logs in and uses the token on every other `/api/**` call:

```bash
curl -X POST localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"phoneNumber":"+919999999999","password":"changeme123"}'
```

## What's implemented vs. what's a stub

| Area | Status |
|---|---|
| WhatsApp webhook (verify + signed inbound) | Implemented |
| Bilingual (EN/HI) conversation state machine | Implemented |
| Doctor self-serve scheduling → slot generation | Implemented (nightly job + manual trigger) |
| Booking, queue numbering | Implemented |
| Live wait estimate, recalibrated from actual consult times | Implemented |
| T-30 / T-20 reminders | Implemented — **but `sendTemplateMessage` needs a Meta-approved template named `queue_wait_reminder` before this actually delivers anything in production** (see PRD §9) |
| No-show grace period + auto-skip | Implemented, 5 min default |
| Doctor console | **REST API only** — `QueueController` exposes call-next/mark-done/skip/etc.; no frontend was built. Wire a small SPA or even a plain HTML page against these endpoints next. |
| Multi-tenant isolation, platform/clinic admin | Not started — Phase 2 in `PHASES.md` |
| Cancel/reschedule via WhatsApp, payments, analytics | Not started — Phase 2/3 |

## Testing

```bash
./mvnw test
```

Current tests are pure unit tests (signature verification, webhook payload parsing, wait
estimate math) — they don't need Postgres/Redis running. Integration tests against a real
Postgres (e.g. via Testcontainers) are a good next addition once Phase 1's exit criteria
(a real doctor's full day on WhatsApp) is being validated.
