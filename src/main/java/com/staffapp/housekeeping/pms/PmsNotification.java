package com.staffapp.housekeeping.pms;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/**
 * A notification to send to the PMS: a room has been cleaned and can be handed over to arriving guests. Recorded by
 * {@link PmsNotifier} in the transaction that marks the room as cleaned, sent by {@link PmsNotificationRelay}.
 */
@Entity
public class PmsNotification {

    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long roomId;

    private Instant cleanedAt;

    private Instant createdAt;

    private Instant sentAt;

    private int attempts;

    private String lastError;

    protected PmsNotification() {
    }

    PmsNotification(Long roomId, Instant cleanedAt, Instant createdAt) {
        this.roomId = roomId;
        this.cleanedAt = cleanedAt;
        this.createdAt = createdAt;
    }

    void markSent(Instant now) {
        attempts++;
        sentAt = now;
        lastError = null;
    }

    /**
     * The PMS client could not send the notification: it stays pending, to be sent on the next run.
     */
    void markFailed(RuntimeException error) {
        attempts++;
        var message = error.toString();
        lastError = message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
    }

    public Long getId() {
        return id;
    }

    public Long getRoomId() {
        return roomId;
    }

    public Instant getCleanedAt() {
        return cleanedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }
}
