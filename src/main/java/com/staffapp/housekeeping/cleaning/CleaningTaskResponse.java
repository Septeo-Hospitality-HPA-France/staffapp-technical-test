package com.staffapp.housekeeping.cleaning;

import java.time.Instant;
import java.time.LocalDate;

public record CleaningTaskResponse(
        Long id,
        Long roomId,
        String roomNumber,
        LocalDate cleaningDate,
        String assignedTo,
        String plannedBy,
        String comment,
        CleaningTaskStatus status,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt) {

    static CleaningTaskResponse from(CleaningTask task) {
        return new CleaningTaskResponse(
                task.getId(), task.getRoom().getId(), task.getRoom().getNumber(), task.getCleaningDate(),
                task.getAssignedTo() == null ? null : task.getAssignedTo().getUsername(), task.getPlannedBy(),
                task.getComment(), task.getStatus(), task.getCreatedAt(), task.getStartedAt(), task.getCompletedAt());
    }
}
