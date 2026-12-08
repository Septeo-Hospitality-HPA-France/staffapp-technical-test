package com.staffapp.housekeeping.cleaning;

public class StaffNotFoundException extends RuntimeException {

    public StaffNotFoundException(String username) {
        super("Staff member not found: " + username);
    }
}
