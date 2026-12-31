package com.staffapp.housekeeping.cleaning;

import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningTaskRepository extends JpaRepository<CleaningTask, Long> {

    Optional<CleaningTask> findByIdAndEstablishmentId(Long id, Long establishmentId);

    boolean existsByRoomIdAndStatusIn(Long roomId, Collection<CleaningTaskStatus> statuses);
}
