package com.staffapp.housekeeping.cleaning;

import java.time.Instant;
import java.time.LocalDate;

public record CleaningTaskResponse(
        Long id,
        RoomSummary room,
        LocalDate date,
        CleaningTaskStatus status,
        AssigneeSummary assignee,
        String comment,
        Instant createdAt,
        Instant startedAt,
        Instant doneAt,
        Instant cancelledAt) {

    public record RoomSummary(Long id, String number) {
    }

    public record AssigneeSummary(Long id, String firstName) {
    }

    /**
     * Must be called within a transaction: reads the room and the assignee of the task.
     */
    static CleaningTaskResponse from(CleaningTask task) {
        var room = task.getRoom();
        var assignee = task.getAssignee();
        return new CleaningTaskResponse(
                task.getId(),
                new RoomSummary(room.getId(), room.getNumber()),
                task.getScheduledDate(),
                task.getStatus(),
                assignee == null ? null : new AssigneeSummary(assignee.getId(), assignee.getFirstName()),
                task.getComment(),
                task.getCreatedAt(),
                task.getStartedAt(),
                task.getDoneAt(),
                task.getCancelledAt());
    }
}
