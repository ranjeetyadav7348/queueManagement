package com.queueflow.scheduling;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SlotRepository extends JpaRepository<Slot, Long> {
    List<Slot> findByDoctorIdAndSlotDateOrderByStartTimeAsc(Long doctorId, LocalDate slotDate);
    Optional<Slot> findByDoctorIdAndSlotDateAndStartTime(Long doctorId, LocalDate slotDate, java.time.LocalTime startTime);
    boolean existsByDoctorIdAndSlotDate(Long doctorId, LocalDate slotDate);

    List<Slot> findByDoctorIdAndSlotDateBetweenOrderBySlotDateAscStartTimeAsc(Long doctorId, LocalDate from, LocalDate to);
}
