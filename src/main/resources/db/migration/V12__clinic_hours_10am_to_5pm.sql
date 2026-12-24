-- Standardise every doctor's availability to 10:00 - 17:00 and rebuild upcoming slots.
--
-- Row-level security is FORCEd on these tables, so a plain UPDATE would silently touch zero
-- rows without a tenant set; loop tenants and set app.tenant_id (transaction-local) per tenant.
-- Slots that already have a booking are left alone so no patient's appointment disappears.
DO $$
DECLARE
    t RECORD;
BEGIN
    FOR t IN SELECT id FROM tenant LOOP
        PERFORM set_config('app.tenant_id', t.id::text, true);

        UPDATE doctor_availability
           SET start_time = TIME '10:00', end_time = TIME '17:00';

        DELETE FROM slot s
         WHERE s.slot_date >= CURRENT_DATE
           AND s.booked_count = 0
           AND NOT EXISTS (SELECT 1 FROM queue_entry q WHERE q.slot_id = s.id);

        -- Regenerate the next 14 days for any doctor/day that no longer has slots.
        INSERT INTO slot (doctor_id, slot_date, start_time, end_time, capacity, booked_count, tenant_id)
        SELECT a.doctor_id, d::date,
               TIME '10:00' + (n * a.slot_minutes) * INTERVAL '1 minute',
               TIME '10:00' + ((n + 1) * a.slot_minutes) * INTERVAL '1 minute',
               1, 0, a.tenant_id
          FROM doctor_availability a
          CROSS JOIN generate_series(CURRENT_DATE, CURRENT_DATE + 13, INTERVAL '1 day') d
          CROSS JOIN LATERAL generate_series(0, (420 / a.slot_minutes) - 1) n
         WHERE a.active
           AND a.day_of_week = EXTRACT(ISODOW FROM d)::int - 1
           AND NOT EXISTS (SELECT 1 FROM slot s
                            WHERE s.doctor_id = a.doctor_id AND s.slot_date = d::date)
        ON CONFLICT (doctor_id, slot_date, start_time) DO NOTHING;
    END LOOP;
END $$;
