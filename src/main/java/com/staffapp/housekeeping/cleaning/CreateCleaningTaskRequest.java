package com.staffapp.housekeeping.cleaning;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record CreateCleaningTaskRequest(
        @NotNull Long roomId,
        @NotNull LocalDate cleaningDate,
        @Size(max = 50) String assignedTo,
        @Size(max = 500) String comment) {
}
