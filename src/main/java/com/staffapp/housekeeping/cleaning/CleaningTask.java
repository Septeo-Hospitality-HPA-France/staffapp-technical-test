package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.error.ConflictException;
import com.staffapp.housekeeping.establishment.Establishment;
import com.staffapp.housekeeping.room.Room;
import com.staffapp.housekeeping.staff.Staff;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The cleaning of a room planned for a day. It goes from {@code TODO} to {@code IN_PROGRESS} to {@code DONE}, without
 * shortcut; a task to do can be {@code CANCELLED} instead. A room has at most one open task ({@code TODO} or
 * {@code IN_PROGRESS}), whatever the dates (unique index in {@code V3__create_cleaning_task.sql}).
 */
@Entity
public class CleaningTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Establishment establishment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;

    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    private CleaningTaskStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    private Staff assignee;

    private String comment;

    private Instant createdAt;

    private Instant startedAt;

    private Instant doneAt;

    private Instant cancelledAt;

    // Two people changing the same task at the same time: the second one gets a conflict instead of overwriting
    @Version
    private long version;

    protected CleaningTask() {
    }

    /**
     * Plans the cleaning of a room for a day, assigned to an employee or to nobody yet.
     */
    CleaningTask(Room room, LocalDate scheduledDate, Staff assignee, String comment, Instant now) {
        this.establishment = room.getEstablishment();
        this.room = room;
        this.scheduledDate = scheduledDate;
        this.assignee = assignee;
        this.comment = comment;
        this.status = CleaningTaskStatus.TODO;
        this.createdAt = now;
    }

    /**
     * Assigns the task to an employee, or to another one, as long as it is open (to do or in progress).
     */
    void assignTo(Staff staff) {
        if (!CleaningTaskStatus.OPEN.contains(status)) {
            throw new ConflictException("Task %d cannot be assigned: its status is %s".formatted(id, status));
        }
        this.assignee = staff;
    }

    /**
     * Starts the cleaning. A task assigned to nobody is assigned to whoever starts it.
     */
    void start(Staff startedBy, Instant now) {
        requireStatus(CleaningTaskStatus.TODO, "started");
        if (assignee == null) {
            assignee = startedBy;
        }
        status = CleaningTaskStatus.IN_PROGRESS;
        startedAt = now;
    }

    /**
     * Ends the cleaning, which must have been started.
     */
    void complete(Instant now) {
        requireStatus(CleaningTaskStatus.IN_PROGRESS, "marked as done");
        status = CleaningTaskStatus.DONE;
        doneAt = now;
    }

    /**
     * Cancels a task to do, planned by mistake for instance: it no longer blocks its room, which is not marked as
     * cleaned.
     */
    void cancel(Instant now) {
        requireStatus(CleaningTaskStatus.TODO, "cancelled");
        status = CleaningTaskStatus.CANCELLED;
        cancelledAt = now;
    }

    boolean isAssignedTo(Staff staff) {
        return assignee != null && assignee.getId().equals(staff.getId());
    }

    private void requireStatus(CleaningTaskStatus expected, String action) {
        if (status != expected) {
            throw new ConflictException(
                    "Task %d cannot be %s: its status is %s, expected %s".formatted(id, action, status, expected));
        }
    }

    public Long getId() {
        return id;
    }

    public Establishment getEstablishment() {
        return establishment;
    }

    public Room getRoom() {
        return room;
    }

    public LocalDate getScheduledDate() {
        return scheduledDate;
    }

    public CleaningTaskStatus getStatus() {
        return status;
    }

    public Staff getAssignee() {
        return assignee;
    }

    public String getComment() {
        return comment;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getDoneAt() {
        return doneAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }
}
