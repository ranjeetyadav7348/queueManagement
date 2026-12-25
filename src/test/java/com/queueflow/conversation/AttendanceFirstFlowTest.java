package com.queueflow.conversation;

import com.queueflow.notification.AttendanceService;
import com.queueflow.notification.AttendanceService.Answer;
import com.queueflow.notification.AttendanceService.Pending;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientService;
import com.queueflow.whatsapp.InboundMessage;
import com.queueflow.whatsapp.WhatsAppClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** A patient with a finished, unconfirmed appointment is asked "did you visit?" before anything else. */
@ExtendWith(MockitoExtension.class)
class AttendanceFirstFlowTest {

    private static final String PHONE = "919876543210";

    @Mock private ConversationSessionStore sessionStore;
    @Mock private WhatsAppClient whatsAppClient;
    @Mock private PatientService patientService;
    @Mock private com.queueflow.doctor.DoctorService doctorService;
    @Mock private com.queueflow.scheduling.SlotRepository slotRepository;
    @Mock private com.queueflow.queueengine.QueueService queueService;
    @Mock private com.queueflow.tenant.TenantService tenantService;
    @Mock private com.queueflow.config.ClinicClock clock;
    @Mock private DoctorWhatsAppMenu doctorMenu;
    @Mock private AttendanceService attendanceService;
    @Mock private com.queueflow.notification.SlotReminderService slotReminderService;

    private ConversationEngine engine;
    private Patient patient;
    private Pending pending;

    @BeforeEach
    void setUp() {
        engine = new ConversationEngine(sessionStore, whatsAppClient, patientService, doctorService, slotRepository,
                queueService, tenantService, clock, doctorMenu, attendanceService, slotReminderService);
        patient = new Patient();
        patient.setId(5L);
        patient.setName("Ravi");
        patient.setAge((short) 34);
        patient.setSex("Male");
        patient.setPhoneNumber(PHONE);
        patient.setPreferredLanguage("hi");
        pending = new Pending(77L, 1L, "Dr. Mehta", 3, "", LocalTime.of(12, 30), LocalTime.of(13, 0));
        lenient().when(doctorMenu.handle(any())).thenReturn(false);
        lenient().when(patientService.findByPhone(PHONE)).thenReturn(Optional.of(patient));
    }

    @Test
    void sayingHiWithAnUnconfirmedPastAppointmentAsksDidYouVisitFirst() {
        when(sessionStore.find(PHONE)).thenReturn(Optional.empty());
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of(pending));

        engine.handleInbound(new InboundMessage(PHONE, "hi", null));

        verify(attendanceService).askAttendance(patient, pending, true);
        ArgumentCaptor<ConversationSession> saved = ArgumentCaptor.forClass(ConversationSession.class);
        verify(sessionStore).save(saved.capture());
        assertEquals(ConversationState.AWAIT_ATTENDANCE, saved.getValue().getState());
        assertEquals(77L, saved.getValue().getPendingEntryId());
        assertEquals("hi", saved.getValue().getLanguage());
        // and nothing from the booking flow went out
        verify(whatsAppClient, never()).sendInteractiveButtons(anyString(), anyString(), any());
        verify(whatsAppClient, never()).sendInteractiveList(anyString(), anyString(), anyString(), any());
    }

    @Test
    void withNothingPendingTheNormalBookingFlowStarts() {
        when(sessionStore.find(PHONE)).thenReturn(Optional.empty());
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of());

        engine.handleInbound(new InboundMessage(PHONE, "hi", null));

        verify(attendanceService, never()).askAttendance(any(), any(), anyBoolean());
        verify(whatsAppClient).sendInteractiveButtons(eq(PHONE), anyString(), any()); // language prompt
    }

    @Test
    void answeringYesRecordsItThenCarriesOnWithBookingAsAReturningPatient() {
        ConversationSession waiting = new ConversationSession(PHONE);
        waiting.setState(ConversationState.AWAIT_ATTENDANCE);
        when(sessionStore.find(PHONE)).thenReturn(Optional.of(waiting));
        when(attendanceService.handlePatientReply(PHONE, "pt:att:y:77")).thenReturn(Optional.of(new Answer(77L, true, patient)));
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of());

        engine.handleInbound(new InboundMessage(PHONE, null, "pt:att:y:77"));

        verify(whatsAppClient).sendText(eq(PHONE), contains("दर्ज")); // Hindi "recorded" acknowledgement
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(whatsAppClient).sendInteractiveButtons(eq(PHONE), body.capture(), any()); // "welcome back, Ravi"
        assertTrue(body.getValue().contains("Ravi"));
    }

    @Test
    void answeringYesToASchedulerPromptJustAcknowledges() {
        when(sessionStore.find(PHONE)).thenReturn(Optional.empty());
        when(attendanceService.handlePatientReply(PHONE, "pt:att:y:77")).thenReturn(Optional.of(new Answer(77L, true, patient)));
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of());

        engine.handleInbound(new InboundMessage(PHONE, null, "pt:att:y:77"));

        verify(whatsAppClient).sendText(eq(PHONE), anyString());
        verify(whatsAppClient, never()).sendInteractiveButtons(anyString(), anyString(), any());
    }

    @Test
    void answeringNoApologisesAndAsksForTheReason() {
        when(sessionStore.find(PHONE)).thenReturn(Optional.empty());
        when(attendanceService.handlePatientReply(PHONE, "pt:att:n:77")).thenReturn(Optional.of(new Answer(77L, false, patient)));

        engine.handleInbound(new InboundMessage(PHONE, null, "pt:att:n:77"));

        ArgumentCaptor<ConversationSession> saved = ArgumentCaptor.forClass(ConversationSession.class);
        verify(sessionStore).save(saved.capture());
        assertEquals(ConversationState.NO_SHOW_REASON, saved.getValue().getState());
        assertEquals(77L, saved.getValue().getPendingEntryId());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WhatsAppClient.ListRow>> rows = ArgumentCaptor.forClass(List.class);
        verify(whatsAppClient).sendInteractiveList(eq(PHONE), contains("खेद"), anyString(), rows.capture());
        assertEquals(6, rows.getValue().size());
    }

    @Test
    void aTappedReasonIsSavedAsReadableEnglishAndTheConversationEnds() {
        ConversationSession s = new ConversationSession(PHONE);
        s.setState(ConversationState.NO_SHOW_REASON);
        s.setPendingEntryId(77L);
        s.setLanguage("en");
        when(sessionStore.find(PHONE)).thenReturn(Optional.of(s));
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of());

        engine.handleInbound(new InboundMessage(PHONE, null, "reason:wait"));

        verify(attendanceService).saveNoShowReason(77L, "Long wait / crowded");
        verify(whatsAppClient).sendText(eq(PHONE), contains("Thank you"));
        verify(sessionStore).clear(PHONE);
    }

    @Test
    void aTypedReasonIsSavedAsWritten() {
        ConversationSession s = new ConversationSession(PHONE);
        s.setState(ConversationState.NO_SHOW_REASON);
        s.setPendingEntryId(77L);
        s.setLanguage("en");
        when(sessionStore.find(PHONE)).thenReturn(Optional.of(s));
        when(attendanceService.pendingForPatient(5L)).thenReturn(List.of());

        engine.handleInbound(new InboundMessage(PHONE, "  my car broke down ", null));

        verify(attendanceService).saveNoShowReason(77L, "my car broke down");
    }

    @Test
    void reasonLabelsFitWhatsAppLimitsInEveryLanguage() {
        for (String lang : List.of("en", "hi", "ta")) {
            for (String key : List.of("reason_better", "reason_busy", "reason_wait", "reason_emergency", "reason_transport", "reason_other")) {
                assertTrue(Messages.get(key, lang).length() <= 24, key + "/" + lang + " exceeds the 24-char list-row title limit");
            }
            assertTrue(Messages.get("reason_list_button", lang).length() <= 20, "list button label too long: " + lang);
            assertTrue(Messages.get("attend_no_ack", lang).length() <= 1024);
        }
    }
}
