package com.staffapp.housekeeping.error;

/**
 * A request that conflicts with the current state of a resource, such as a second open cleaning task on a room or a
 * forbidden change of status.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
