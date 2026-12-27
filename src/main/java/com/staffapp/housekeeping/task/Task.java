package com.staffapp.housekeeping.task;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;

public record Task(
        @NotNull @Positive Long roomId,
        @NotNull LocalDate scheduledDate,
        Long assigneeId,
        String comment
) {
}
