package com.staffapp.housekeeping.pms;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PmsNotificationRepository extends JpaRepository<PmsNotification, Long> {

    /**
     * Locks the oldest notifications still to send, until the end of the transaction. Notifications locked by another
     * instance of the application are skipped: two instances never send the same notification at the same time.
     */
    @Query(value = """
            SELECT * FROM pms_notification
            WHERE sent_at IS NULL
            ORDER BY id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<PmsNotification> lockPending(int limit);
}
