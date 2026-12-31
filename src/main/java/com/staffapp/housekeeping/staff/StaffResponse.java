package com.staffapp.housekeeping.staff;

/**
 * A staff member, as a manager needs it to assign a task. The username, which is the login, is not exposed.
 */
public record StaffResponse(Long id, String firstName, StaffRole role) {

    static StaffResponse from(Staff staff) {
        return new StaffResponse(staff.getId(), staff.getFirstName(), staff.getRole());
    }
}
