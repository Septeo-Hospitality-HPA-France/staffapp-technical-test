package com.staffapp.housekeeping.pms;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PmsNotificationRepository extends JpaRepository<PmsNotification, Long> {

    /**
     * Locks notifications still to send, until the end of the transaction: the least attempted first, then the oldest,
     * so that notifications the PMS keeps refusing do not fill every batch. Notifications locked by another instance of
     * the application are skipped: two instances never send the same notification at the same time.
     */
    @Query(value = """
            SELECT * FROM pms_notification
            WHERE sent_at IS NULL
            ORDER BY attempts, id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED""", nativeQuery = true)
    List<PmsNotification> lockPending(int limit);
}
