package com.queueflow.scheduling;

import com.queueflow.config.ClinicClock;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.patient.Patient;
import com.queueflow.patient.PatientRepository;
import com.queueflow.queueengine.QueueEntry;
import com.queueflow.queueengine.QueueEntryRepository;
import com.queueflow.queueengine.QueueService;
import com.queueflow.queueengine.QueueStatus;
import com.queueflow.whatsapp.WhatsAppClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorSlotServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);
    private static final long DOCTOR = 1L;

    @Mock private SlotRepository slotRepository;
    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private QueueService queueService;
    @Mock private PatientRepository patientRepository;
    @Mock private DoctorAvailabilityRepository availabilityRepository;
    @Mock private WhatsAppClient whatsAppClient;
    @Mock private ClinicClock clock;

    private DoctorSlotService service;

    @BeforeEach
    void setUp() {
        service = new DoctorSlotService(slotRepository, queueEntryRepository, queueService, patientRepository,
                availabilityRepository, whatsAppClient, clock);
        lenient().when(clock.today()).thenReturn(TODAY);
    }

    private void nowIs(int hour, int minute) {
        lenient().when(clock.now()).thenReturn(LocalDateTime.of(TODAY, LocalTime.of(hour, minute)));
    }

    private Slot slot(long id, LocalDate date, int startHour, int startMin, int minutes, int booked) {
        LocalTime start = LocalTime.of(startHour, startMin);
        Slot s = new Slot(DOCTOR, date, start, start.plusMinutes(minutes), (short) 1);
        s.setId(id);
        s.setTenantId(7L);
        s.setBookedCount((short) booked);
        return s;
    }

    @Test
    void extendTodayAddsSlotsAfterTheLastOneUsingItsLength() {
        nowIs(9, 0);
        List<Slot> existing = List.of(slot(1, TODAY, 10, 0, 10, 0), slot(2, TODAY, 10, 10, 10, 0), slot(3, TODAY, 10, 20, 10, 0));
        when(slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(DOCTOR, TODAY)).thenReturn(existing);
        when(slotRepository.findByDoctorIdAndSlotDateAndStartTime(eq(DOCTOR), eq(TODAY), any())).thenReturn(Optional.empty());

        var result = service.extendToday(DOCTOR, 7L, 30);

        ArgumentCaptor<Slot> saved = ArgumentCaptor.forClass(Slot.class);
        verify(slotRepository, times(3)).save(saved.capture());
        assertEquals(3, result.slotsAdded());
        assertEquals(LocalTime.of(10, 30), saved.getAllValues().get(0).getStartTime());
        assertEquals(LocalTime.of(11, 0), result.newEnd());
        saved.getAllValues().forEach(s -> {
            assertEquals(7L, s.getTenantId());
            assertEquals(1, s.getCapacity());
        });
    }

    @Test
    void extendTodayNeverCreatesSlotsInThePastOrPastMidnight() {
        nowIs(23, 32);
        when(slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(DOCTOR, TODAY)).thenReturn(List.of());
        when(availabilityRepository.findByDoctorIdAndActiveTrue(DOCTOR)).thenReturn(List.of());
        when(slotRepository.findByDoctorIdAndSlotDateAndStartTime(eq(DOCTOR), eq(TODAY), any())).thenReturn(Optional.empty());

        var result = service.extendToday(DOCTOR, 7L, 120);

        ArgumentCaptor<Slot> saved = ArgumentCaptor.forClass(Slot.class);
        verify(slotRepository, atLeastOnce()).save(saved.capture());
        assertEquals(LocalTime.of(23, 40), saved.getAllValues().get(0).getStartTime()); // next boundary after 23:32
        assertEquals(1, result.slotsAdded()); // 23:50-00:00 would wrap past midnight, so it is skipped
    }

    @Test
    void closeDayCancelsBookedPatientsNotifiesThemAndClosesTheSlot() {
        nowIs(9, 0);
        LocalDate tomorrow = TODAY.plusDays(1);
        Slot booked = slot(10, tomorrow, 10, 0, 10, 1);
        Slot empty = slot(11, tomorrow, 10, 10, 10, 0);
        when(slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(DOCTOR, tomorrow)).thenReturn(List.of(booked, empty));
        QueueEntry entry = new QueueEntry(DOCTOR, 5L, 10L, tomorrow, 1);
        entry.setId(99L);
        when(queueEntryRepository.findBySlotIdAndStatus(10L, QueueStatus.BOOKED)).thenReturn(List.of(entry));
        when(queueEntryRepository.findBySlotIdAndStatus(11L, QueueStatus.BOOKED)).thenReturn(List.of());
        Patient patient = new Patient();
        patient.setPhoneNumber("919999999999");
        patient.setPreferredLanguage("hi");
        when(patientRepository.findById(5L)).thenReturn(Optional.of(patient));
        when(slotRepository.findById(10L)).thenReturn(Optional.of(booked));
        when(slotRepository.findById(11L)).thenReturn(Optional.of(empty));

        var result = service.closeDay(DOCTOR, "Dr. Mehta", tomorrow);

        assertEquals(2, result.slotsClosed());
        assertEquals(1, result.patientsCancelled());
        verify(queueService).cancel(99L);
        assertEquals(0, booked.getCapacity());
        assertEquals(0, empty.getCapacity());
        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(whatsAppClient).sendText(eq("919999999999"), msg.capture());
        assertTrue(msg.getValue().contains("Dr. Mehta"));
        assertTrue(msg.getValue().contains("कल")); // Hindi patient gets "tomorrow" in Hindi
    }

    @Test
    void closingTodayLeavesSlotsThatHaveAlreadyStartedAlone() {
        nowIs(11, 5);
        Slot past = slot(20, TODAY, 10, 0, 10, 0);
        Slot future = slot(21, TODAY, 12, 0, 10, 0);
        when(slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(DOCTOR, TODAY)).thenReturn(List.of(past, future));
        when(queueEntryRepository.findBySlotIdAndStatus(21L, QueueStatus.BOOKED)).thenReturn(List.of());
        when(slotRepository.findById(21L)).thenReturn(Optional.of(future));

        var result = service.closeDay(DOCTOR, "Dr. Mehta", TODAY);

        assertEquals(1, result.slotsClosed());
        assertEquals(1, past.getCapacity());
        assertEquals(0, future.getCapacity());
        verifyNoInteractions(queueService, whatsAppClient);
    }

    @Test
    void reopenDayRestoresOnlyClosedFutureSlots() {
        nowIs(9, 0);
        LocalDate tomorrow = TODAY.plusDays(1);
        Slot closed = slot(30, tomorrow, 10, 0, 10, 0);
        closed.setCapacity((short) 0);
        Slot open = slot(31, tomorrow, 10, 10, 10, 0);
        when(slotRepository.findByDoctorIdAndSlotDateOrderByStartTimeAsc(DOCTOR, tomorrow)).thenReturn(List.of(closed, open));

        assertEquals(1, service.reopenDay(DOCTOR, tomorrow));
        assertEquals(1, closed.getCapacity());
        verify(slotRepository, times(1)).save(any(Slot.class));
    }

    @Test
    void summaryMarksADayClosedOnlyWhenEverySlotHasZeroCapacity() {
        Slot a = slot(40, TODAY, 10, 0, 10, 0);
        Slot b = slot(41, TODAY, 10, 10, 10, 0);
        a.setCapacity((short) 0);
        b.setCapacity((short) 0);
        when(slotRepository.findByDoctorIdAndSlotDateBetweenOrderBySlotDateAscStartTimeAsc(DOCTOR, TODAY, TODAY.plusDays(1)))
                .thenReturn(List.of(a, b));

        var days = service.summarize(DOCTOR, TODAY, 2);

        assertTrue(days.get(0).closed());
        assertFalse(days.get(1).hasSlots()); // no slots tomorrow = a day off, not "closed"
        assertFalse(days.get(1).closed());
    }

    @Test
    void windowRejectsPastAndTooFarDates() {
        assertTrue(DoctorSlotService.withinWindow(TODAY, TODAY));
        assertTrue(DoctorSlotService.withinWindow(TODAY.plusDays(13), TODAY));
        assertFalse(DoctorSlotService.withinWindow(TODAY.minusDays(1), TODAY));
        assertFalse(DoctorSlotService.withinWindow(TODAY.plusDays(14), TODAY));
    }
}
