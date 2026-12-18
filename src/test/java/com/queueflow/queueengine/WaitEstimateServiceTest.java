package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WaitEstimateServiceTest {

    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private SlotRepository slotRepository;
    @Mock private DoctorAvailabilityRepository availabilityRepository;

    private WaitEstimateService service;

    @BeforeEach
    void setUp() {
        QueueflowProperties.Queue queueProps = new QueueflowProperties.Queue(10, 5, List.of(30, 20));
        QueueflowProperties properties = new QueueflowProperties(null, queueProps, null, null);
        service = new WaitEstimateService(queueEntryRepository, slotRepository, availabilityRepository, properties);
    }

    @Test
    void countsOnlyPendingPatientsAheadAndUsesActualConsultTimes() {
        LocalDate today = LocalDate.now();
        Slot slot = new Slot(1L, today, LocalTime.of(9, 0), LocalTime.of(9, 10), (short) 1);
        when(slotRepository.findById(10L)).thenReturn(Optional.of(slot));

        QueueEntry ahead = new QueueEntry(1L, 100L, 10L, 1);
        ahead.setStatus(QueueStatus.BOOKED);

        QueueEntry alreadyDone = new QueueEntry(1L, 101L, 10L, 2);
        alreadyDone.setStatus(QueueStatus.DONE);
        alreadyDone.setConsultDurationSeconds(600); // this doctor is actually taking 10 min/patient today

        QueueEntry target = new QueueEntry(1L, 102L, 10L, 3);
        target.setStatus(QueueStatus.BOOKED);

        when(queueEntryRepository.findForDoctorOnDate(1L, today)).thenReturn(List.of(ahead, alreadyDone, target));

        WaitEstimateService.Estimate estimate = service.estimateFor(target);

        assertEquals(1, estimate.patientsAhead());
        assertEquals(10, estimate.estimatedWaitMinutes()); // 1 patient ahead * 600s actual avg = 10 min
    }

    @Test
    void fallsBackToConfiguredDefaultSlotLengthWhenNoCompletedConsultsYet() {
        LocalDate today = LocalDate.now();
        Slot slot = new Slot(1L, today, LocalTime.of(9, 0), LocalTime.of(9, 10), (short) 1);
        when(slotRepository.findById(10L)).thenReturn(Optional.of(slot));
        when(availabilityRepository.findByDoctorIdAndActiveTrue(1L)).thenReturn(List.of());

        QueueEntry ahead = new QueueEntry(1L, 100L, 10L, 1);
        ahead.setStatus(QueueStatus.ARRIVED);
        QueueEntry target = new QueueEntry(1L, 101L, 10L, 2);
        target.setStatus(QueueStatus.BOOKED);

        when(queueEntryRepository.findForDoctorOnDate(1L, today)).thenReturn(List.of(ahead, target));

        WaitEstimateService.Estimate estimate = service.estimateFor(target);

        assertEquals(1, estimate.patientsAhead());
        assertEquals(10, estimate.estimatedWaitMinutes()); // falls back to queueflow.queue.default-slot-minutes = 10
    }
}
