package com.queueflow.conversation;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.Doctor;
import com.queueflow.scheduling.DoctorSlotService;
import com.queueflow.scheduling.DoctorSlotService.CloseResult;
import com.queueflow.scheduling.DoctorSlotService.DaySummary;
import com.queueflow.whatsapp.WhatsAppClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorSlotMenuTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final LocalDate TOMORROW = TODAY.plusDays(1);
    private static final String PHONE = "919876543210";

    @Mock private DoctorSlotService slotService;
    @Mock private WhatsAppClient whatsAppClient;
    @Mock private ClinicClock clock;

    private DoctorSlotMenu menu;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        menu = new DoctorSlotMenu(slotService, whatsAppClient, clock);
        lenient().when(clock.today()).thenReturn(TODAY);
        doctor = new Doctor();
        doctor.setId(1L);
        doctor.setTenantId(7L);
        doctor.setName("Dr. Mehta");
    }

    private DaySummary day(LocalDate date, int total, int open, int booked) {
        return new DaySummary(date, total, open, booked, total == 0 ? null : LocalTime.of(10, 0), total == 0 ? null : LocalTime.of(17, 0));
    }

    @Test
    void recognisesOnlyItsOwnIds() {
        assertTrue(DoctorSlotMenu.isSlotInput("dr:slots"));
        assertTrue(DoctorSlotMenu.isSlotInput("dr:sl:close:tomorrow"));
        assertFalse(DoctorSlotMenu.isSlotInput("dr:report"));
        assertFalse(DoctorSlotMenu.isSlotInput("st:list"));
    }

    @Test
    void menuListsTheSlotActions() {
        menu.handle(PHONE, "dr:slots", doctor);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WhatsAppClient.ListRow>> rows = ArgumentCaptor.forClass(List.class);
        verify(whatsAppClient).sendInteractiveList(eq(PHONE), anyString(), anyString(), rows.capture());
        assertTrue(rows.getValue().stream().anyMatch(r -> r.id().equals("dr:sl:close:tomorrow")));
        assertTrue(rows.getValue().stream().anyMatch(r -> r.id().equals("dr:sl:ext")));
        rows.getValue().forEach(r -> assertTrue(r.title().length() <= 24, "WhatsApp row title limit: " + r.title()));
    }

    @Test
    void closingTomorrowWithBookingsAsksForConfirmationAndDoesNotCloseYet() {
        when(slotService.summarize(1L, TOMORROW, 1)).thenReturn(List.of(day(TOMORROW, 42, 42, 3)));
        when(slotService.bookedPatientsAffected(1L, TOMORROW)).thenReturn(3);

        menu.handle(PHONE, "dr:sl:close:tomorrow", doctor);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WhatsAppClient.Button>> buttons = ArgumentCaptor.forClass(List.class);
        verify(whatsAppClient).sendInteractiveButtons(eq(PHONE), contains("3 patients are already booked"), buttons.capture());
        assertEquals("dr:sl:cfm:" + TOMORROW, buttons.getValue().get(0).id());
        buttons.getValue().forEach(b -> assertTrue(b.title().length() <= 20, "WhatsApp button title limit: " + b.title()));
        verify(slotService, never()).closeDay(any(), any(), any());
    }

    @Test
    void closingTomorrowWithNoBookingsClosesImmediately() {
        when(slotService.summarize(1L, TOMORROW, 1)).thenReturn(List.of(day(TOMORROW, 42, 42, 0)));
        when(slotService.bookedPatientsAffected(1L, TOMORROW)).thenReturn(0);
        when(slotService.closeDay(1L, "Dr. Mehta", TOMORROW)).thenReturn(new CloseResult(42, 0));

        menu.handle(PHONE, "dr:sl:close:tomorrow", doctor);

        verify(slotService).closeDay(1L, "Dr. Mehta", TOMORROW);
        verify(whatsAppClient).sendText(eq(PHONE), contains("is now closed"));
    }

    @Test
    void confirmingClosesAndReportsCancelledPatients() {
        when(slotService.closeDay(1L, "Dr. Mehta", TOMORROW)).thenReturn(new CloseResult(42, 3));

        menu.handle(PHONE, "dr:sl:cfm:" + TOMORROW, doctor);

        verify(whatsAppClient).sendText(eq(PHONE), contains("3 booked patients were cancelled and informed"));
    }

    @Test
    void confirmingAnOutOfWindowDateIsIgnored() {
        menu.handle(PHONE, "dr:sl:cfm:" + TODAY.minusDays(3), doctor);
        menu.handle(PHONE, "dr:sl:cfm:not-a-date", doctor);

        verify(slotService, never()).closeDay(any(), any(), any());
        verify(whatsAppClient, times(2)).sendInteractiveList(eq(PHONE), anyString(), anyString(), any());
    }

    @Test
    void tappingAnAlreadyClosedDayInThePickerReopensIt() {
        when(slotService.summarize(1L, TOMORROW, 1)).thenReturn(List.of(day(TOMORROW, 42, 0, 0)));
        when(slotService.reopenDay(1L, TOMORROW)).thenReturn(42);

        menu.handle(PHONE, "dr:sl:day:" + TOMORROW, doctor);

        verify(slotService).reopenDay(1L, TOMORROW);
        verify(whatsAppClient).sendText(eq(PHONE), contains("is open again"));
    }

    @Test
    void extendReportsTheNewFinishTime() {
        when(slotService.extendToday(1L, 7L, 60)).thenReturn(new DoctorSlotService.ExtendResult(6, LocalTime.of(18, 0)));

        menu.handle(PHONE, "dr:sl:ext:60", doctor);

        verify(whatsAppClient).sendText(eq(PHONE), contains("6:00 PM"));
    }
}
