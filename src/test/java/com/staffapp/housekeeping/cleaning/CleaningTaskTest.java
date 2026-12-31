package com.staffapp.housekeeping.cleaning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.staffapp.housekeeping.error.ConflictException;
import com.staffapp.housekeeping.room.Room;
import com.staffapp.housekeeping.staff.Staff;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The life cycle of a task: to do, then in progress, then done, without shortcut. A task to do can be cancelled.
 */
class CleaningTaskTest {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 14);
    private static final Instant PLANNED_AT = Instant.parse("2026-07-13T18:00:00Z");
    private static final Instant STARTED_AT = Instant.parse("2026-07-14T09:00:00Z");
    private static final Instant DONE_AT = Instant.parse("2026-07-14T10:30:00Z");
    private static final Instant CANCELLED_AT = Instant.parse("2026-07-14T08:00:00Z");

    private final Staff alice = staff(1L);
    private final Staff bob = staff(2L);

    @Test
    @DisplayName("A planned task is to do")
    void aPlannedTaskIsToDo() {
        var task = task(alice);

        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.TODO);
        assertThat(task.getScheduledDate()).isEqualTo(DAY);
        assertThat(task.getCreatedAt()).isEqualTo(PLANNED_AT);
    }

    @Test
    @DisplayName("Goes from to do to in progress, then to done")
    void goesFromToDoToInProgressThenToDone() {
        var task = task(alice);

        task.start(alice, STARTED_AT);
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.IN_PROGRESS);
        assertThat(task.getStartedAt()).isEqualTo(STARTED_AT);

        task.complete(DONE_AT);
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.DONE);
        assertThat(task.getDoneAt()).isEqualTo(DONE_AT);
    }

    @Test
    @DisplayName("Cannot be done without being started")
    void cannotBeDoneWithoutBeingStarted() {
        var task = task(alice);

        assertThatThrownBy(() -> task.complete(DONE_AT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("its status is TODO, expected IN_PROGRESS");
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.TODO);
        assertThat(task.getDoneAt()).isNull();
    }

    @Test
    @DisplayName("Cannot be started twice")
    void cannotBeStartedTwice() {
        var task = task(alice);
        task.start(alice, STARTED_AT);

        assertThatThrownBy(() -> task.start(alice, DONE_AT)).isInstanceOf(ConflictException.class);
        assertThat(task.getStartedAt()).isEqualTo(STARTED_AT);
    }

    @Test
    @DisplayName("Cannot be started again once done")
    void cannotBeStartedAgainOnceDone() {
        var task = task(alice);
        task.start(alice, STARTED_AT);
        task.complete(DONE_AT);

        assertThatThrownBy(() -> task.start(alice, DONE_AT)).isInstanceOf(ConflictException.class);
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.DONE);
    }

    @Test
    @DisplayName("Starting a task assigned to nobody assigns it to whoever starts it")
    void startingAnUnassignedTaskAssignsIt() {
        var task = task(null);

        task.start(bob, STARTED_AT);

        assertThat(task.getAssignee()).isSameAs(bob);
    }

    @Test
    @DisplayName("Starting an assigned task keeps its assignee")
    void startingAnAssignedTaskKeepsItsAssignee() {
        var task = task(alice);

        task.start(bob, STARTED_AT);

        assertThat(task.getAssignee()).isSameAs(alice);
    }

    @Test
    @DisplayName("Can be assigned to someone else until it is done")
    void canBeReassignedUntilItIsDone() {
        var task = task(alice);
        task.assignTo(bob);
        assertThat(task.getAssignee()).isSameAs(bob);

        task.start(bob, STARTED_AT);
        task.assignTo(alice);
        assertThat(task.getAssignee()).isSameAs(alice);

        task.complete(DONE_AT);
        assertThatThrownBy(() -> task.assignTo(bob)).isInstanceOf(ConflictException.class);
        assertThat(task.getAssignee()).isSameAs(alice);
    }

    @Test
    @DisplayName("A task to do can be cancelled")
    void aTaskToDoCanBeCancelled() {
        var task = task(alice);

        task.cancel(CANCELLED_AT);

        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.CANCELLED);
        assertThat(task.getCancelledAt()).isEqualTo(CANCELLED_AT);
    }

    @Test
    @DisplayName("A task in progress or done cannot be cancelled")
    void aTaskInProgressOrDoneCannotBeCancelled() {
        var task = task(alice);
        task.start(alice, STARTED_AT);
        assertThatThrownBy(() -> task.cancel(CANCELLED_AT)).isInstanceOf(ConflictException.class);

        task.complete(DONE_AT);
        assertThatThrownBy(() -> task.cancel(CANCELLED_AT)).isInstanceOf(ConflictException.class);
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.DONE);
    }

    @Test
    @DisplayName("A cancelled task can be neither started, done nor assigned")
    void aCancelledTaskCanBeNeitherStartedDoneNorAssigned() {
        var task = task(alice);
        task.cancel(CANCELLED_AT);

        assertThatThrownBy(() -> task.start(alice, STARTED_AT)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> task.complete(DONE_AT)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> task.assignTo(bob)).isInstanceOf(ConflictException.class);
        assertThat(task.getStatus()).isEqualTo(CleaningTaskStatus.CANCELLED);
    }

    @Test
    @DisplayName("Knows whether it is assigned to an employee")
    void knowsWhetherItIsAssignedToAnEmployee() {
        assertThat(task(alice).isAssignedTo(alice)).isTrue();
        assertThat(task(alice).isAssignedTo(bob)).isFalse();
        assertThat(task(null).isAssignedTo(alice)).isFalse();
    }

    private static CleaningTask task(Staff assignee) {
        return new CleaningTask(mock(Room.class), DAY, assignee, null, PLANNED_AT);
    }

    private static Staff staff(Long id) {
        var staff = mock(Staff.class);
        when(staff.getId()).thenReturn(id);
        return staff;
    }
}
