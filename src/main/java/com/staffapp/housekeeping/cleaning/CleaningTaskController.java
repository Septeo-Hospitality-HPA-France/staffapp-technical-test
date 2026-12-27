package com.staffapp.housekeeping.cleaning;

import com.staffapp.housekeeping.tenant.CurrentEstablishment;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cleaning-tasks")
public class CleaningTaskController {

    private final CleaningTaskService service;

    public CleaningTaskController(CleaningTaskService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<CleaningTaskResponse> create(@Valid @RequestBody CreateCleaningTaskRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        var task = service.create(request, CurrentEstablishment.getId(), jwt.getSubject());
        return ResponseEntity.created(URI.create("/api/cleaning-tasks/" + task.id())).body(task);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF', 'MANAGER')")
    public Page<CleaningTaskResponse> list(
            @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) CleaningTaskStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.list(CurrentEstablishment.getId(), date, status, page, size);
    }

    @PatchMapping("/{id}/assignment")
    @PreAuthorize("hasRole('MANAGER')")
    public CleaningTaskResponse assign(@PathVariable Long id, @Valid @RequestBody AssignCleaningTaskRequest request) {
        return service.assign(id, request.assignedTo(), CurrentEstablishment.getId());
    }

    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('STAFF', 'MANAGER')")
    public CleaningTaskResponse start(@PathVariable Long id) {
        return service.start(id, CurrentEstablishment.getId());
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('STAFF', 'MANAGER')")
    public CleaningTaskResponse complete(@PathVariable Long id) {
        return service.complete(id, CurrentEstablishment.getId());
    }
}
