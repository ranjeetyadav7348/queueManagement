package com.queueflow.scheduling;

import com.queueflow.doctor.DoctorAvailability;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.tenant.TenantService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Regression test for a real bug: generating slots up to an end time close to midnight
 * (e.g. 23:50) used to infinite-loop and OOM the JVM, because the slot cursor was a
 * LocalTime advanced with plusMinutes - which wraps at midnight back to 00:00, and
 * 00:00 always compares as "still before" a late-evening end time.
 */
@ExtendWith(MockitoExtension.class)
class SlotGenerationServiceTest {

    @Mock private DoctorAvailabilityRepository availabilityRepository;
    @Mock private SlotRepository slotRepository;
    @Mock private TenantService tenantService;

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void terminatesAndProducesExactSlotCountWhenEndTimeIsNearMidnight() {
        LocalDate monday = LocalDate.of(2026, 12, 21); // a Monday
        DoctorAvailability availability = new DoctorAvailability(
                1L, DayOfWeek.MONDAY, LocalTime.of(0, 0), LocalTime.of(23, 50), (short) 10);
        availability.setTenantId(1L);

        when(availabilityRepository.findByActiveTrue()).thenReturn(List.of(availability));
        when(slotRepository.existsByDoctorIdAndSlotDate(1L, monday)).thenReturn(false);

        SlotGenerationService service = new SlotGenerationService(availabilityRepository, slotRepository, tenantService);
        service.generateForRange(monday, monday.plusDays(1));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Slot>> captor = ArgumentCaptor.forClass(List.class);
        verify(slotRepository).saveAll(captor.capture());

        List<Slot> slots = captor.getValue();
        assertEquals(143, slots.size()); // (23h50m = 1430 min) / 10 min
        assertEquals(LocalTime.of(0, 0), slots.get(0).getStartTime());
        assertEquals(LocalTime.of(23, 50), slots.get(slots.size() - 1).getEndTime());
        slots.forEach(s -> assertEquals(1L, s.getTenantId()));
    }

    @Test
    void skipsGenerationWhenSlotsAlreadyExistForThatDoctorAndDay() {
        LocalDate monday = LocalDate.of(2026, 12, 21);
        DoctorAvailability availability = new DoctorAvailability(
                1L, DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(13, 0), (short) 10);
        availability.setTenantId(1L);

        when(availabilityRepository.findByActiveTrue()).thenReturn(List.of(availability));
        when(slotRepository.existsByDoctorIdAndSlotDate(1L, monday)).thenReturn(true);

        SlotGenerationService service = new SlotGenerationService(availabilityRepository, slotRepository, tenantService);
        service.generateForRange(monday, monday.plusDays(1));

        verify(slotRepository, never()).saveAll(anyList());
    }
}
