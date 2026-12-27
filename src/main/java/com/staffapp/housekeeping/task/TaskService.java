package com.staffapp.housekeeping.task;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.staffapp.housekeeping.room.Room;
import com.staffapp.housekeeping.room.RoomRepository;
import com.staffapp.housekeeping.staff.Staff;
import com.staffapp.housekeeping.staff.StaffRepository;
import java.util.List;
import java.time.Instant;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

@Service
public class TaskService {

    private final RoomRepository roomRepository;
    private final StaffRepository staffRepository;
    private final CleaningTaskRepository taskRepository;

    public TaskService(RoomRepository roomRepository, StaffRepository staffRepository,
                       CleaningTaskRepository taskRepository) {
        this.roomRepository = roomRepository;
        this.staffRepository = staffRepository;
        this.taskRepository = taskRepository;
    }

    @Transactional
    public CleaningTask terminateTask(Long taskId, Long establishmentId) {
        CleaningTask task = taskRepository.findByIdAndRoom_Establishment_Id(taskId, establishmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found"));

        if (task.getStatus() != Status.IN_PROGRESS) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an in-progress task can be terminated");
        }

        task.complete();
        task.getRoom().markCleaned(Instant.now());
        return task;
    }

    @Transactional
    public CleaningTask createTask(Task input, Long establishmentId) {
        Room room = roomRepository.findByIdAndEstablishmentId(input.roomId(), establishmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));

        if (taskRepository.existsByRoomIdAndStatusIn(room.getId(), List.of(Status.TODO, Status.IN_PROGRESS))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room already has an open cleaning task");
        }

        Staff assignee = input.assigneeId() == null ? null : staffRepository
                .findByIdAndEstablishmentId(input.assigneeId(), establishmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));

        try {
            return taskRepository.saveAndFlush(
                    new CleaningTask(room, input.scheduledDate(), assignee, input.comment()));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && "uk_cleaning_task_open_room".equals(violation.getConstraintName())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Room already has an open cleaning task", exception);
                }
            }
            throw exception;
        }
    }
}
