package com.queueflow.queueengine;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, Long> {

    List<QueueEntry> findByDoctorIdAndVisitDateOrderByQueueNumberAsc(Long doctorId, LocalDate visitDate);

    @Query("select coalesce(max(q.queueNumber), 0) from QueueEntry q where q.doctorId = :doctorId and q.visitDate = :date")
    int findMaxQueueNumberForDoctorOnDate(@Param("doctorId") Long doctorId, @Param("date") LocalDate date);

    List<QueueEntry> findByPatientIdAndStatusIn(Long patientId, List<QueueStatus> statuses);

    boolean existsByPatientIdAndStatus(Long patientId, QueueStatus status);

    List<QueueEntry> findByVisitDateAndStatus(LocalDate visitDate, QueueStatus status);

    List<QueueEntry> findBySlotIdAndStatus(Long slotId, QueueStatus status);

    List<QueueEntry> findByVisitDateBetween(LocalDate from, LocalDate to);

    /** Priority patients are called first without renumbering anyone - see QueueEntry.priority. */
    Optional<QueueEntry> findFirstByDoctorIdAndStatusInOrderByPriorityDescQueueNumberAsc(Long doctorId, List<QueueStatus> statuses);

    List<QueueEntry> findByCalledAtIsNotNullAndArrivedAtIsNullAndStatus(QueueStatus status);
}
