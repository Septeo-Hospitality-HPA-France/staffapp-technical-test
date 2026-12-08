package com.staffapp.housekeeping.cleaning;

import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningTaskRepository extends JpaRepository<CleaningTask, Long> {

    Page<CleaningTask> findByRoom_Establishment_Id(Long establishmentId, Pageable pageable);

    Page<CleaningTask> findByRoom_Establishment_IdAndCleaningDate(
            Long establishmentId, LocalDate cleaningDate, Pageable pageable);

    Page<CleaningTask> findByRoom_Establishment_IdAndStatus(
            Long establishmentId, CleaningTaskStatus status, Pageable pageable);

    Page<CleaningTask> findByRoom_Establishment_IdAndCleaningDateAndStatus(
            Long establishmentId, LocalDate cleaningDate, CleaningTaskStatus status, Pageable pageable);

    java.util.Optional<CleaningTask> findByIdAndRoomEstablishmentId(Long id, Long establishmentId);
}
