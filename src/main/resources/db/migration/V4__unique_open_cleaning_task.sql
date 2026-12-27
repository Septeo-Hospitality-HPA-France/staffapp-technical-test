CREATE UNIQUE INDEX uk_cleaning_task_open_room
    ON cleaning_task (room_id)
    WHERE status IN ('TODO', 'IN_PROGRESS');
