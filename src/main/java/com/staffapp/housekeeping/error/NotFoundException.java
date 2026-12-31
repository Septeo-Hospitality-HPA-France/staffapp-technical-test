package com.staffapp.housekeeping.error;

/**
 * A resource that does not exist, or that belongs to another establishment: both are answered with 404, so that an
 * establishment cannot find out what another one holds.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
