package com.queueflow.queueengine;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QueueEntryRepository extends JpaRepository<QueueEntry, Long> {

    @Query("""
        select q from QueueEntry q
        where q.doctorId = :doctorId and q.slotId in
            (select s.id from com.queueflow.scheduling.Slot s where s.doctorId = :doctorId and s.slotDate = :date)
        order by q.queueNumber asc
        """)
    List<QueueEntry> findForDoctorOnDate(@Param("doctorId") Long doctorId, @Param("date") LocalDate date);

    @Query("""
        select coalesce(max(q.queueNumber), 0) from QueueEntry q
        where q.doctorId = :doctorId and q.slotId in
            (select s.id from com.queueflow.scheduling.Slot s where s.doctorId = :doctorId and s.slotDate = :date)
        """)
    int findMaxQueueNumberForDoctorOnDate(@Param("doctorId") Long doctorId, @Param("date") LocalDate date);

    List<QueueEntry> findByPatientIdAndStatusIn(Long patientId, List<QueueStatus> statuses);

    Optional<QueueEntry> findFirstByDoctorIdAndStatusInOrderByQueueNumberAsc(Long doctorId, List<QueueStatus> statuses);

    List<QueueEntry> findByCalledAtIsNotNullAndArrivedAtIsNullAndStatus(QueueStatus status);
}
