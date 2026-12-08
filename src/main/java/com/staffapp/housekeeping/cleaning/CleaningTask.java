package com.staffapp.housekeeping.cleaning;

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

@Entity
public class CleaningTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    private Staff assignedTo;

    private String plannedBy;

    private LocalDate cleaningDate;

    private String comment;

    @Enumerated(EnumType.STRING)
    private CleaningTaskStatus status;

    private Instant createdAt;

    private Instant startedAt;

    private Instant completedAt;

    @Version
    private long version;

    protected CleaningTask() {
    }

    public CleaningTask(Room room, Staff assignedTo, String plannedBy,
            LocalDate cleaningDate, String comment, Instant createdAt) {
        this.room = room;
        this.assignedTo = assignedTo;
        this.plannedBy = plannedBy;
        this.cleaningDate = cleaningDate;
        this.comment = comment;
        this.createdAt = createdAt;
        this.status = CleaningTaskStatus.TODO;
    }

    public void start(Instant now) {
        if (status != CleaningTaskStatus.TODO) {
            throw new CleaningTaskConflictException("Only a task to do can be started");
        }
        status = CleaningTaskStatus.IN_PROGRESS;
        startedAt = now;
    }

    public void complete(Instant now) {
        if (status != CleaningTaskStatus.IN_PROGRESS) {
            throw new CleaningTaskConflictException("Only an in-progress task can be completed");
        }
        status = CleaningTaskStatus.DONE;
        completedAt = now;
    }

    public void assignTo(Staff staff) {
        if (status != CleaningTaskStatus.TODO) {
            throw new CleaningTaskConflictException("Only a task to do can be assigned");
        }
        assignedTo = staff;
    }

    public Long getId() { return id; }
    public Room getRoom() { return room; }
    public Staff getAssignedTo() { return assignedTo; }
    public String getPlannedBy() { return plannedBy; }
    public LocalDate getCleaningDate() { return cleaningDate; }
    public String getComment() { return comment; }
    public CleaningTaskStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
