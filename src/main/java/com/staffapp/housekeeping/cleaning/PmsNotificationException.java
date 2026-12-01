package com.staffapp.housekeeping.cleaning;

public class PmsNotificationException extends RuntimeException {

    public PmsNotificationException(Throwable cause) {
        super("The PMS could not be notified that the room is clean", cause);
    }
}
