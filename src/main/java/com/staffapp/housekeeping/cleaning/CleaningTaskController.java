package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.security.CurrentUser;
import com.staffapp.housekeeping.tenant.CurrentEstablishment;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/cleaning-tasks")
public class CleaningTaskController {

    private final CleaningTaskService cleaningTaskService;

    public CleaningTaskController(CleaningTaskService cleaningTaskService) {
        this.cleaningTaskService = cleaningTaskService;
    }

    /**
     * Plans the cleaning of a room. Managers only.
     */
    @PostMapping
    public ResponseEntity<CleaningTaskResponse> plan(@Valid @RequestBody PlanCleaningTaskRequest request) {
        var task = cleaningTaskService.plan(CurrentEstablishment.getId(), request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(task.id())
                .toUri();
        return ResponseEntity.created(location).body(task);
    }

    @GetMapping("/{id}")
    public CleaningTaskResponse get(@PathVariable Long id) {
        return cleaningTaskService.get(id, CurrentEstablishment.getId());
    }

    /**
     * Assigns a task, or hands it over to another employee. Managers only.
     */
    @PutMapping("/{id}/assignee")
    public CleaningTaskResponse assign(@PathVariable Long id, @Valid @RequestBody AssignCleaningTaskRequest request) {
        return cleaningTaskService.assign(id, CurrentEstablishment.getId(), request);
    }

    @PostMapping("/{id}/start")
    public CleaningTaskResponse start(@PathVariable Long id, Authentication authentication) {
        return cleaningTaskService.start(id, CurrentEstablishment.getId(), CurrentUser.from(authentication));
    }

    /**
     * Ends the cleaning: the room is marked as cleaned.
     */
    @PostMapping("/{id}/complete")
    public CleaningTaskResponse complete(@PathVariable Long id, Authentication authentication) {
        return cleaningTaskService.complete(id, CurrentEstablishment.getId(), CurrentUser.from(authentication));
    }
}
