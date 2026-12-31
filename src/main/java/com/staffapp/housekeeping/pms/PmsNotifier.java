package com.staffapp.housekeeping.pms;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tells the PMS about the changes it must know, through an outbox: the notification is recorded in the transaction of
 * the change, and only sent to the PMS once that transaction has committed.
 */
@Component
public class PmsNotifier {

    private final PmsNotificationRepository notificationRepository;
    private final Clock clock;

    public PmsNotifier(PmsNotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    /**
     * Records that the PMS must be told that a room is clean. Must be called in the transaction that marks the room as
     * cleaned (hence {@code MANDATORY}): if that transaction rolls back, the PMS is told nothing.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void roomCleaned(Long roomId, Instant cleanedAt) {
        notificationRepository.save(
                new PmsNotification(roomId, cleanedAt, clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }
}
