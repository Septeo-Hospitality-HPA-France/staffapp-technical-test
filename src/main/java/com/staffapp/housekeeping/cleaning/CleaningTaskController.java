package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.tenant.CurrentEstablishment;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
}
