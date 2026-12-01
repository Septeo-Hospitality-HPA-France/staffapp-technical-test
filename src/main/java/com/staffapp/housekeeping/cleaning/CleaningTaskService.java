package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.pms.PmsClient;
import com.staffapp.housekeeping.room.RoomNotFoundException;
import com.staffapp.housekeeping.room.RoomRepository;
import com.staffapp.housekeeping.staff.StaffRepository;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CleaningTaskService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CleaningTaskRepository taskRepository;
    private final RoomRepository roomRepository;
    private final StaffRepository staffRepository;
    private final PmsClient pmsClient;

    public CleaningTaskService(CleaningTaskRepository taskRepository, RoomRepository roomRepository,
            StaffRepository staffRepository, PmsClient pmsClient) {
        this.taskRepository = taskRepository;
        this.roomRepository = roomRepository;
        this.staffRepository = staffRepository;
        this.pmsClient = pmsClient;
    }

    @Transactional
    public CleaningTaskResponse create(CreateCleaningTaskRequest request, Long establishmentId, String username) {
        staffRepository.findByUsernameAndEstablishmentId(username, establishmentId)
                .orElseThrow(() -> new StaffNotFoundException(username));
        var room = roomRepository.findByIdAndEstablishmentId(request.roomId(), establishmentId)
                .orElseThrow(() -> new RoomNotFoundException(request.roomId()));
        var assignee = request.assignedTo() == null || request.assignedTo().isBlank()
                ? null
                : staffRepository.findByUsernameAndEstablishmentId(request.assignedTo(), establishmentId)
                        .orElseThrow(() -> new StaffNotFoundException(request.assignedTo()));
        try {
            var task = new CleaningTask(room, assignee, username, request.cleaningDate(), request.comment(), Instant.now());
            return CleaningTaskResponse.from(taskRepository.saveAndFlush(task));
        } catch (DataIntegrityViolationException exception) {
            throw new CleaningTaskConflictException("This room already has an open cleaning task");
        }
    }

    @Transactional(readOnly = true)
    public Page<CleaningTaskResponse> list(Long establishmentId, LocalDate date, CleaningTaskStatus status,
            int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page must be non-negative and size must be between 1 and 100");
        }
        var pageable = PageRequest.of(page, size,
                Sort.by("cleaningDate").ascending().and(Sort.by("id").ascending()));
        Page<CleaningTask> tasks;
        if (date == null && status == null) {
            tasks = taskRepository.findByRoom_Establishment_Id(establishmentId, pageable);
        } else if (date != null && status == null) {
            tasks = taskRepository.findByRoom_Establishment_IdAndCleaningDate(establishmentId, date, pageable);
        } else if (date == null) {
            tasks = taskRepository.findByRoom_Establishment_IdAndStatus(establishmentId, status, pageable);
        } else {
            tasks = taskRepository.findByRoom_Establishment_IdAndCleaningDateAndStatus(
                    establishmentId, date, status, pageable);
        }
        return tasks.map(CleaningTaskResponse::from);
    }

    @Transactional
    public CleaningTaskResponse start(Long id, Long establishmentId) {
        var task = findTask(id, establishmentId);
        task.start(Instant.now());
        return CleaningTaskResponse.from(taskRepository.saveAndFlush(task));
    }

    @Transactional
    public CleaningTaskResponse assign(Long id, String username, Long establishmentId) {
        var task = findTask(id, establishmentId);
        var assignee = staffRepository.findByUsernameAndEstablishmentId(username, establishmentId)
                .orElseThrow(() -> new StaffNotFoundException(username));
        task.assignTo(assignee);
        return CleaningTaskResponse.from(taskRepository.saveAndFlush(task));
    }

    @Transactional
    public CleaningTaskResponse complete(Long id, Long establishmentId) {
        var task = findTask(id, establishmentId);
        var completedAt = Instant.now();
        task.complete(completedAt);
        task.getRoom().markCleanedAt(completedAt);
        taskRepository.saveAndFlush(task);
        try {
            pmsClient.notifyRoomCleaned(task.getRoom().getId(), completedAt);
        } catch (RuntimeException exception) {
            throw new PmsNotificationException(exception);
        }
        return CleaningTaskResponse.from(task);
    }

    private CleaningTask findTask(Long id, Long establishmentId) {
        return taskRepository.findByIdAndRoomEstablishmentId(id, establishmentId)
                .orElseThrow(() -> new CleaningTaskNotFoundException(id));
    }
}
