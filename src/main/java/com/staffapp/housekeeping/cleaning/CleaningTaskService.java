package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.error.ConflictException;
import com.staffapp.housekeeping.error.InvalidReferenceException;
import com.staffapp.housekeeping.error.NotFoundException;
import com.staffapp.housekeeping.pms.PmsNotifier;
import com.staffapp.housekeeping.room.Room;
import com.staffapp.housekeeping.room.RoomRepository;
import com.staffapp.housekeeping.security.CurrentUser;
import com.staffapp.housekeeping.staff.Staff;
import com.staffapp.housekeeping.staff.StaffRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * The cleaning tasks of an establishment. Every method takes the establishment of the request and only ever reads or
 * changes its data: a task, room or employee of another establishment is reported as not found.
 */
@Service
public class CleaningTaskService {

    private static final String OPEN_TASK_INDEX = "uk_cleaning_task_open_room";

    // A room can have several tasks on the same day (done or cancelled ones): the id keeps the order stable from page
    // to page
    private static final Sort DAY_THEN_ROOM = Sort.by("scheduledDate", "room.number", "id");

    private final CleaningTaskRepository taskRepository;
    private final RoomRepository roomRepository;
    private final StaffRepository staffRepository;
    private final PmsNotifier pmsNotifier;
    private final Clock clock;

    public CleaningTaskService(CleaningTaskRepository taskRepository, RoomRepository roomRepository,
            StaffRepository staffRepository, PmsNotifier pmsNotifier, Clock clock) {
        this.taskRepository = taskRepository;
        this.roomRepository = roomRepository;
        this.staffRepository = staffRepository;
        this.pmsNotifier = pmsNotifier;
        this.clock = clock;
    }

    /**
     * Plans the cleaning of a room. Refused if the room already has an open task, whatever its date.
     */
    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public CleaningTaskResponse plan(Long establishmentId, PlanCleaningTaskRequest request) {
        var room = roomRepository.findByIdAndEstablishmentId(request.roomId(), establishmentId)
                .orElseThrow(() -> new InvalidReferenceException("Room " + request.roomId() + " not found"));
        var assignee = request.assigneeId() == null ? null : findEmployee(request.assigneeId(), establishmentId);
        if (taskRepository.existsByRoomIdAndStatusIn(room.getId(), CleaningTaskStatus.OPEN)) {
            throw openTaskConflict(room);
        }
        var comment = StringUtils.hasText(request.comment()) ? request.comment().strip() : null;
        var task = new CleaningTask(room, request.date(), assignee, comment, now());
        try {
            taskRepository.saveAndFlush(task);
        } catch (DataIntegrityViolationException exception) {
            // A concurrent request planned a task on the same room between the check above and this insert: the
            // unique index of the database caught it
            if (exception.getMostSpecificCause().getMessage().contains(OPEN_TASK_INDEX)) {
                throw openTaskConflict(room);
            }
            throw exception;
        }
        return CleaningTaskResponse.from(task);
    }

    @Transactional(readOnly = true)
    public CleaningTaskResponse get(Long id, Long establishmentId) {
        return CleaningTaskResponse.from(findTask(id, establishmentId));
    }

    /**
     * Lists the tasks of the establishment, of a day and with a status when they are given, ordered by day then room.
     */
    @Transactional(readOnly = true)
    public PageResponse<CleaningTaskResponse> list(Long establishmentId, LocalDate date, CleaningTaskStatus status,
            int page, int size) {
        var tasks = taskRepository.findAll(CleaningTaskRepository.matching(establishmentId, date, status),
                PageRequest.of(page, size, DAY_THEN_ROOM));
        return PageResponse.from(tasks.map(CleaningTaskResponse::from));
    }

    /**
     * Assigns a task, or hands it over to another employee, as long as it is not done.
     */
    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public CleaningTaskResponse assign(Long id, Long establishmentId, AssignCleaningTaskRequest request) {
        var task = findTask(id, establishmentId);
        task.assignTo(findEmployee(request.staffId(), establishmentId));
        return CleaningTaskResponse.from(task);
    }

    /**
     * Cancels a task to do, planned by mistake for instance: the room can be planned again, and is neither marked as
     * cleaned nor announced to the PMS. A task in progress or done cannot be cancelled.
     */
    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public CleaningTaskResponse cancel(Long id, Long establishmentId) {
        var task = findTask(id, establishmentId);
        task.cancel(now());
        return CleaningTaskResponse.from(task);
    }

    /**
     * Starts the cleaning. A manager can start any task; an employee, a task assigned to them or to nobody, which is
     * then assigned to them.
     */
    @Transactional
    public CleaningTaskResponse start(Long id, Long establishmentId, CurrentUser user) {
        var task = findTask(id, establishmentId);
        var employee = findCurrentEmployee(user, establishmentId);
        if (!user.manager() && task.getAssignee() != null && !task.isAssignedTo(employee)) {
            throw assignedToSomeoneElse(task);
        }
        task.start(employee, now());
        return CleaningTaskResponse.from(task);
    }

    /**
     * Ends the cleaning, marks the room as cleaned and tells the PMS, so that the reception can hand the keys over. The
     * PMS is told once this transaction has committed (see {@link PmsNotifier}). A manager can end any task; an
     * employee, a task assigned to them.
     */
    @Transactional
    public CleaningTaskResponse complete(Long id, Long establishmentId, CurrentUser user) {
        var task = findTask(id, establishmentId);
        var employee = findCurrentEmployee(user, establishmentId);
        if (!user.manager() && !task.isAssignedTo(employee)) {
            throw assignedToSomeoneElse(task);
        }
        var now = now();
        task.complete(now);
        task.getRoom().markCleaned(now);
        pmsNotifier.roomCleaned(task.getRoom().getId(), now);
        return CleaningTaskResponse.from(task);
    }

    /**
     * The token says who the user is; their staff record must be in the establishment of the request too.
     */
    private Staff findCurrentEmployee(CurrentUser user, Long establishmentId) {
        return staffRepository.findByUsernameAndEstablishmentId(user.username(), establishmentId)
                .orElseThrow(() -> new AccessDeniedException("You are not an employee of this establishment"));
    }

    private static AccessDeniedException assignedToSomeoneElse(CleaningTask task) {
        return new AccessDeniedException("Task " + task.getId() + " is assigned to someone else");
    }

    private CleaningTask findTask(Long id, Long establishmentId) {
        return taskRepository.findByIdAndEstablishmentId(id, establishmentId)
                .orElseThrow(() -> new NotFoundException("Cleaning task " + id + " not found"));
    }

    private Staff findEmployee(Long id, Long establishmentId) {
        return staffRepository.findByIdAndEstablishmentId(id, establishmentId)
                .orElseThrow(() -> new InvalidReferenceException("Employee " + id + " not found"));
    }

    /**
     * Truncated to the microsecond, the precision of PostgreSQL: the returned time is the one stored.
     */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static ConflictException openTaskConflict(Room room) {
        return new ConflictException("Room " + room.getNumber() + " already has an open cleaning task");
    }
}
