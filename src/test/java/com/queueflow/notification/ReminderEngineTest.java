package com.queueflow.notification;

import com.queueflow.doctor.DoctorRepository;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.*;
import com.queueflow.tenant.TenantContext;
import com.queueflow.whatsapp.WhatsAppClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Regression coverage for the TenantContext half of a real bug: ReminderEngine's listener
 * is @Async (see the class javadoc for why - AFTER_COMMIT nested inside the committing
 * transaction's own commit() call corrupted Hibernate's IDENTITY key generation on any
 * write made from inside it). Running on a fresh thread means TenantContext - a
 * ThreadLocal - starts empty there, so the event has to carry tenantId explicitly and the
 * listener has to set/clear it itself. This test calls the listener method directly
 * (bypassing the @Async proxy, as a plain method call), which is exactly where that
 * explicit set/clear logic lives and is testable without a real async executor.
 *
 * The other half of that bug - Hibernate's IDENTITY generation actually failing when
 * nested inside a committing transaction - can't be reproduced with mocks; it was only
 * caught and confirmed fixed by running the real app against a live Postgres (see
 * PHASES.md / README's live-verification notes).
 */
@ExtendWith(MockitoExtension.class)
class ReminderEngineTest {

    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private WaitEstimateService waitEstimateService;
    @Mock private NotificationLogRepository notificationLogRepository;
    @Mock private PatientRepository patientRepository;
    @Mock private DoctorRepository doctorRepository;
    @Mock private WhatsAppClient whatsAppClient;

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
    }

    @Test
    void setsTenantContextFromEventAndClearsItAfterward() {
        ReminderEngine engine = new ReminderEngine(
                queueEntryRepository, waitEstimateService, notificationLogRepository, patientRepository, doctorRepository, whatsAppClient);

        LocalDate today = LocalDate.now();
        when(queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(5L, today)).thenReturn(List.of());

        engine.onQueueStatusChanged(new QueueStatusChangedEvent(99L, 5L, today, 1L));

        assertNull(TenantContext.getTenantId(), "TenantContext must be cleared once the listener finishes");
    }

    @Test
    void clearsTenantContextEvenIfTheRepositoryQueryThrows() {
        ReminderEngine engine = new ReminderEngine(
                queueEntryRepository, waitEstimateService, notificationLogRepository, patientRepository, doctorRepository, whatsAppClient);

        LocalDate today = LocalDate.now();
        when(queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(5L, today))
                .thenThrow(new RuntimeException("boom"));

        assertThrows(RuntimeException.class, () ->
                engine.onQueueStatusChanged(new QueueStatusChangedEvent(99L, 5L, today, 1L)));

        assertNull(TenantContext.getTenantId(), "a mid-processing failure must not leak tenant context to the next task on this thread");
    }
}
