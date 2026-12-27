package com.staffapp.housekeeping.task;

import com.staffapp.housekeeping.room.Room;
import com.staffapp.housekeeping.staff.Staff;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "cleaning_task")
public class CleaningTask {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @Column(nullable = false)
    private LocalDate scheduledDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private Staff assignee;

    @Column(columnDefinition = "text")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.TODO;

    protected CleaningTask() {
    }

    public CleaningTask(Room room, LocalDate scheduledDate, Staff assignee, String comment) {
        this.room = room;
        this.scheduledDate = scheduledDate;
        this.assignee = assignee;
        this.comment = comment;
    }

    public void complete() {
        if (status != Status.IN_PROGRESS) {
            throw new IllegalStateException("Only an in-progress task can be terminated");
        }
        status = Status.DONE;
    }

    public Long getId() { return id; }
    public Room getRoom() { return room; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public Staff getAssignee() { return assignee; }
    public String getComment() { return comment; }
    public Status getStatus() { return status; }
}
