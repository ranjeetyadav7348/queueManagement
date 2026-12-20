package com.queueflow.queueengine;

import com.queueflow.config.QueueflowProperties;
import com.queueflow.doctor.DoctorAvailabilityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WaitEstimateServiceTest {

    @Mock private QueueEntryRepository queueEntryRepository;
    @Mock private DoctorAvailabilityRepository availabilityRepository;

    private WaitEstimateService service;
    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() {
        QueueflowProperties.Queue queueProps = new QueueflowProperties.Queue(10, 5, List.of(30, 20));
        QueueflowProperties properties = new QueueflowProperties(null, null, null, queueProps, null, null);
        service = new WaitEstimateService(queueEntryRepository, availabilityRepository, properties);
    }

    private QueueEntry entry(long id, int queueNumber, QueueStatus status) {
        QueueEntry e = new QueueEntry(1L, 100L + id, 10L, today, queueNumber);
        e.setId(id);
        e.setStatus(status);
        return e;
    }

    @Test
    void countsOnlyPendingPatientsAheadAndUsesActualConsultTimes() {
        QueueEntry ahead = entry(1, 1, QueueStatus.BOOKED);

        QueueEntry alreadyDone = entry(2, 2, QueueStatus.DONE);
        alreadyDone.setConsultDurationSeconds(600); // this doctor is actually taking 10 min/patient today

        QueueEntry target = entry(3, 3, QueueStatus.BOOKED);

        when(queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(1L, today))
                .thenReturn(List.of(ahead, alreadyDone, target));

        WaitEstimateService.Estimate estimate = service.estimateFor(target);

        assertEquals(1, estimate.patientsAhead());
        assertEquals(10, estimate.estimatedWaitMinutes()); // 1 patient ahead * 600s actual avg = 10 min
    }

    @Test
    void fallsBackToConfiguredDefaultSlotLengthWhenNoCompletedConsultsYet() {
        when(availabilityRepository.findByDoctorIdAndActiveTrue(1L)).thenReturn(List.of());

        QueueEntry ahead = entry(1, 1, QueueStatus.ARRIVED);
        QueueEntry target = entry(2, 2, QueueStatus.BOOKED);

        when(queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(1L, today))
                .thenReturn(List.of(ahead, target));

        WaitEstimateService.Estimate estimate = service.estimateFor(target);

        assertEquals(1, estimate.patientsAhead());
        assertEquals(10, estimate.estimatedWaitMinutes()); // falls back to queueflow.queue.default-slot-minutes = 10
    }

    @Test
    void priorityPatientIsNotCountedBehindANonPriorityPatientAheadOfThemInQueueNumber() {
        // booked 1st, no priority flag - should NOT block a later priority patient
        QueueEntry earlyNonPriority = entry(1, 1, QueueStatus.BOOKED);
        // booked 3rd, flagged priority - still counts as ahead of a later non-priority patient
        QueueEntry laterPriority = entry(2, 3, QueueStatus.BOOKED);
        laterPriority.setPriority(true);
        laterPriority.setPriorityReason("SENIOR_CITIZEN");

        when(availabilityRepository.findByDoctorIdAndActiveTrue(1L)).thenReturn(List.of());
        when(queueEntryRepository.findByDoctorIdAndVisitDateOrderByQueueNumberAsc(1L, today))
                .thenReturn(List.of(earlyNonPriority, laterPriority));

        WaitEstimateService.Estimate priorityEstimate = service.estimateFor(laterPriority);
        assertEquals(0, priorityEstimate.patientsAhead(), "priority patient outranks the earlier non-priority booking");

        WaitEstimateService.Estimate nonPriorityEstimate = service.estimateFor(earlyNonPriority);
        assertEquals(1, nonPriorityEstimate.patientsAhead(), "non-priority patient is behind the priority one regardless of booking order");
    }
}
