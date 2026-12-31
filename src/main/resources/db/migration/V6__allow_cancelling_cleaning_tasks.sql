-- A task to do can be cancelled, for instance when it was planned by mistake. A cancelled task is not open: it no
-- longer blocks its room (the unique index of the open tasks only covers TODO and IN_PROGRESS), and the room is
-- neither marked as cleaned nor announced to the PMS.
ALTER TABLE cleaning_task
    DROP CONSTRAINT ck_cleaning_task_status;
ALTER TABLE cleaning_task
    ADD CONSTRAINT ck_cleaning_task_status CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE', 'CANCELLED'));
ALTER TABLE cleaning_task
    ADD COLUMN cancelled_at TIMESTAMP WITH TIME ZONE;
