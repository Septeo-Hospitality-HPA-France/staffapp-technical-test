package com.staffapp.housekeeping.task;

import com.staffapp.housekeeping.TestcontainersConfiguration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TaskConcurrencyTest {

    @Autowired private TaskService service;
    @Autowired private JdbcTemplate jdbc;
    @MockitoSpyBean private CleaningTaskRepository repository;

    @Test
    void concurrentCreationsProduceOneTaskAndOneConflict() throws Exception {
        var barrier = new CyclicBarrier(2);
        // Both transactions must see no task before either inserts one.
        doAnswer(invocation -> {
            Boolean result = jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM cleaning_task
                    WHERE room_id = 2 AND status IN ('TODO', 'IN_PROGRESS'))
                    """, Boolean.class);
            barrier.await(10, TimeUnit.SECONDS);
            return result;
        }).when(repository).existsByRoomIdAndStatusIn(eq(2L), anyCollection());

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(this::createTask);
            var second = executor.submit(this::createTask);
            var results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter(HttpStatus.CREATED::equals).count());
            assertEquals(1, results.stream().filter(HttpStatus.CONFLICT::equals).count());
            assertEquals(1L, jdbc.queryForObject(
                    "SELECT count(*) FROM cleaning_task WHERE room_id = 2", Long.class));
        } finally {
            jdbc.update("DELETE FROM cleaning_task WHERE room_id = 2");
        }
    }

    private HttpStatus createTask() {
        try {
            service.createTask(new Task(2L, LocalDate.of(2026, 12, 28), null, null), 1L);
            return HttpStatus.CREATED;
        } catch (ResponseStatusException exception) {
            return HttpStatus.valueOf(exception.getStatusCode().value());
        }
    }
}
