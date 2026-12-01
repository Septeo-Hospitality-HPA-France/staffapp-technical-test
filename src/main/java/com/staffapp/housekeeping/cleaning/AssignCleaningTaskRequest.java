package com.staffapp.housekeeping.cleaning;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssignCleaningTaskRequest(@NotBlank @Size(max = 50) String assignedTo) {
}
