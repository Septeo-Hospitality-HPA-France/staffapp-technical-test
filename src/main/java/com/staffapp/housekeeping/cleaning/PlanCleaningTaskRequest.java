package com.staffapp.housekeeping.cleaning;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Plans the cleaning of a room for a day, today or later. The assignee is optional: the task can be assigned later.
 */
public record PlanCleaningTaskRequest(
        @NotNull Long roomId,
        @NotNull @FutureOrPresent LocalDate date,
        Long assigneeId,
        @Size(max = 500) String comment) {
}
