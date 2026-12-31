package com.staffapp.housekeeping.pms;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs the relay every {@code app.pms.relay.interval}, a few seconds after the previous run has ended. Disabled with
 * {@code app.pms.relay.enabled=false}, in the tests that run the relay themselves.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.pms.relay.enabled", havingValue = "true", matchIfMissing = true)
class PmsRelayScheduling {

    private final PmsNotificationRelay relay;

    PmsRelayScheduling(PmsNotificationRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${app.pms.relay.interval}")
    void sendPendingNotifications() {
        relay.sendPending();
    }
}
