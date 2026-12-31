package com.staffapp.housekeeping.cleaning;

import java.util.Set;

/**
 * The status of a cleaning task: to do, then in progress, then done.
 */
public enum CleaningTaskStatus {
    TODO,
    IN_PROGRESS,
    DONE;

    /**
     * The statuses of an open task: a room has at most one open task at a time.
     */
    static final Set<CleaningTaskStatus> OPEN = Set.of(TODO, IN_PROGRESS);
}
