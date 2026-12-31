package com.staffapp.housekeeping.cleaning;

import jakarta.validation.constraints.NotNull;

/**
 * Assigns a task to an employee of the establishment.
 */
public record AssignCleaningTaskRequest(@NotNull Long staffId) {
}
