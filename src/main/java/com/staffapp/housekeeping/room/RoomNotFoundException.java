package com.staffapp.housekeeping.room;

public class RoomNotFoundException extends RuntimeException {

    public RoomNotFoundException(Long id) {
        super("Room not found: " + id);
    }
}
