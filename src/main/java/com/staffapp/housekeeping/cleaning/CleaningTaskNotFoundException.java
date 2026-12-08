package com.staffapp.housekeeping.cleaning;

public class CleaningTaskNotFoundException extends RuntimeException {

    public CleaningTaskNotFoundException(Long id) {
        super("Cleaning task not found: " + id);
    }
}
