package com.staffapp.housekeeping.task;

import java.util.Collection;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningTaskRepository extends JpaRepository<CleaningTask, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CleaningTask> findByIdAndRoom_Establishment_Id(Long id, Long establishmentId);

    boolean existsByRoomIdAndStatusIn(Long roomId, Collection<Status> statuses);
}
