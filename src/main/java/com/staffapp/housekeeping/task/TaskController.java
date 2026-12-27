package com.staffapp.housekeeping.task;

import com.staffapp.housekeeping.tenant.CurrentEstablishment;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/task")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping("/create")
    @PreAuthorize("hasRole('MANAGER')")
    @ResponseStatus(HttpStatus.CREATED)
    public void createTask(@Valid @RequestBody Task newTask) {
        Long establishmentId = CurrentEstablishment.getId();
        taskService.createTask(newTask, establishmentId);
    }

    @PostMapping("/{id}/terminate")
    @PreAuthorize("hasAnyRole('STAFF', 'MANAGER')")
    public void terminateTask(@PathVariable("id") Long id) {
        Long establishmentId = CurrentEstablishment.getId();
        this.taskService.terminateTask(id, establishmentId);
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED, "Task termination is not implemented yet");
    }
}
