package com.staffapp.housekeeping.staff;

import com.staffapp.housekeeping.tenant.CurrentEstablishment;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    /**
     * Lists the staff members of the current establishment, to choose whom to assign a task to.
     */
    @GetMapping
    public List<StaffResponse> list() {
        return staffService.findByEstablishment(CurrentEstablishment.getId());
    }
}
