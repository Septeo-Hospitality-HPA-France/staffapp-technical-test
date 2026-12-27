package com.staffapp.housekeeping.task;

import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CleaningTaskRepository extends JpaRepository<CleaningTask, Long> {

    boolean existsByRoomIdAndStatusIn(Long roomId, Collection<Status> statuses);
}
