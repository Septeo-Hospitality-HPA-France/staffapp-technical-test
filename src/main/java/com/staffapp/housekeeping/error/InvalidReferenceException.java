package com.staffapp.housekeeping.error;

/**
 * A request body that refers to a room or an employee that does not exist in the current establishment. Answered with
 * 422: the request is well formed, but cannot be processed.
 */
public class InvalidReferenceException extends RuntimeException {

    public InvalidReferenceException(String message) {
        super(message);
    }
}
