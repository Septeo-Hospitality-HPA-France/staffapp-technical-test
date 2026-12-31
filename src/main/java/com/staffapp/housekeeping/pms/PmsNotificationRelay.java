package com.staffapp.housekeeping.pms;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends the pending notifications to the PMS, the least attempted first, then the oldest. Run every few seconds by
 * {@link PmsRelayScheduling}.
 * <p>
 * A notification is marked as sent once the PMS client has accepted it. One it could not send stays pending and is
 * sent again on a later run, after the notifications that were attempted fewer times: those the PMS keeps refusing do
 * not hold the others back. The PMS is never told about a cleaning that was not committed, but may be told twice about
 * the same one, if the application stops between sending a notification and recording it as sent: room and time of
 * cleaning identify a notification, so that the PMS can ignore a duplicate.
 */
@Component
class PmsNotificationRelay {

    private static final Logger LOG = LoggerFactory.getLogger(PmsNotificationRelay.class);

    private static final int BATCH_SIZE = 100;

    private final PmsNotificationRepository notificationRepository;
    private final PmsClient pmsClient;
    private final Clock clock;

    PmsNotificationRelay(PmsNotificationRepository notificationRepository, PmsClient pmsClient, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.pmsClient = pmsClient;
        this.clock = clock;
    }

    /**
     * Sends a batch of pending notifications. The notifications stay locked until the outcome of each one is recorded.
     */
    @Transactional
    public void sendPending() {
        for (var notification : notificationRepository.lockPending(BATCH_SIZE)) {
            try {
                pmsClient.notifyRoomCleaned(notification.getRoomId(), notification.getCleanedAt());
                notification.markSent(now());
            } catch (RuntimeException exception) {
                notification.markFailed(exception);
                LOG.warn("PMS notification {} for room {} not sent (attempt {}), will be sent again: {}",
                        notification.getId(), notification.getRoomId(), notification.getAttempts(),
                        exception.toString());
            }
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
