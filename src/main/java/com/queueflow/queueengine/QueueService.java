package com.queueflow.queueengine;

import com.queueflow.scheduling.Slot;
import com.queueflow.scheduling.SlotRepository;
import com.queueflow.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueueService {

    private static final List<QueueStatus> PENDING_STATUSES = List.of(QueueStatus.BOOKED, QueueStatus.ARRIVED);

    private final QueueEntryRepository queueEntryRepository;
    private final SlotRepository slotRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public QueueEntry bookSlot(Long doctorId, Long patientId, Long slotId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found: " + slotId));
        if (!slot.hasCapacity()) {
            throw new IllegalStateException("Slot is already full: " + slotId);
        }
        slot.setBookedCount((short) (slot.getBookedCount() + 1));
        slotRepository.save(slot);

        int nextNumber = queueEntryRepository.findMaxQueueNumberForDoctorOnDate(doctorId, slot.getSlotDate()) + 1;
        QueueEntry entry = new QueueEntry(doctorId, patientId, slotId, nextNumber);
        entry.setTenantId(TenantContext.getTenantId());
        entry = queueEntryRepository.save(entry);

        publishChange(doctorId, slot.getSlotDate(), entry.getId());
        return entry;
    }

    @Transactional
    public QueueEntry markArrived(Long queueEntryId) {
        QueueEntry entry = getOrThrow(queueEntryId);
        entry.setArrivedAt(Instant.now());
        if (entry.getCalledAt() != null) {
            entry.setStatus(QueueStatus.IN_CONSULT);
        } else {
            entry.setStatus(QueueStatus.ARRIVED);
        }
        queueEntryRepository.save(entry);
        publishChangeForEntry(entry);
        return entry;
    }

    /** Doctor console "call next": picks the earliest not-yet-called pending entry. */
    @Transactional
    public QueueEntry callNext(Long doctorId) {
        QueueEntry entry = queueEntryRepository
                .findFirstByDoctorIdAndStatusInOrderByQueueNumberAsc(doctorId, PENDING_STATUSES)
                .orElseThrow(() -> new IllegalStateException("No pending patients for doctor " + doctorId));

        entry.setCalledAt(Instant.now());
        if (entry.getStatus() == QueueStatus.ARRIVED) {
            entry.setStatus(QueueStatus.IN_CONSULT);
        }
        // else: still BOOKED (not checked in yet) - left as-is; NoShowGraceScheduler watches it.
        queueEntryRepository.save(entry);
        publishChangeForEntry(entry);
        return entry;
    }

    @Transactional
    public QueueEntry markDone(Long queueEntryId) {
        QueueEntry entry = getOrThrow(queueEntryId);
        Instant now = Instant.now();
        Instant consultStart = entry.getCalledAt() != null ? entry.getCalledAt() : entry.getArrivedAt();
        entry.setCompletedAt(now);
        if (consultStart != null) {
            entry.setConsultDurationSeconds((int) Duration.between(consultStart, now).toSeconds());
        }
        entry.setStatus(QueueStatus.DONE);
        queueEntryRepository.save(entry);
        publishChangeForEntry(entry);
        return entry;
    }

    @Transactional
    public QueueEntry skip(Long queueEntryId) {
        QueueEntry entry = getOrThrow(queueEntryId);
        entry.setStatus(QueueStatus.SKIPPED);
        queueEntryRepository.save(entry);
        publishChangeForEntry(entry);
        return entry;
    }

    @Transactional
    public QueueEntry markNoShow(Long queueEntryId) {
        QueueEntry entry = getOrThrow(queueEntryId);
        entry.setStatus(QueueStatus.NO_SHOW);
        queueEntryRepository.save(entry);
        publishChangeForEntry(entry);
        log.info("Queue entry {} marked NO_SHOW after grace period", queueEntryId);
        return entry;
    }

    @Transactional
    public QueueEntry cancel(Long queueEntryId) {
        QueueEntry entry = getOrThrow(queueEntryId);
        entry.setStatus(QueueStatus.CANCELLED);
        queueEntryRepository.save(entry);
        slotRepository.findById(entry.getSlotId()).ifPresent(slot -> {
            slot.setBookedCount((short) Math.max(0, slot.getBookedCount() - 1));
            slotRepository.save(slot);
        });
        publishChangeForEntry(entry);
        return entry;
    }

    public List<QueueEntry> findActiveForPatient(Long patientId) {
        return queueEntryRepository.findByPatientIdAndStatusIn(patientId,
                List.of(QueueStatus.BOOKED, QueueStatus.ARRIVED, QueueStatus.IN_CONSULT));
    }

    QueueEntry getOrThrow(Long queueEntryId) {
        return queueEntryRepository.findById(queueEntryId)
                .orElseThrow(() -> new IllegalArgumentException("Queue entry not found: " + queueEntryId));
    }

    private void publishChangeForEntry(QueueEntry entry) {
        slotRepository.findById(entry.getSlotId())
                .map(Slot::getSlotDate)
                .ifPresent(date -> publishChange(entry.getDoctorId(), date, entry.getId()));
    }

    private void publishChange(Long doctorId, java.time.LocalDate date, Long entryId) {
        eventPublisher.publishEvent(new QueueStatusChangedEvent(doctorId, date, entryId));
    }
}
