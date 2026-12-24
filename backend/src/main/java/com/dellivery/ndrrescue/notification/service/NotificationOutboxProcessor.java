package com.dellivery.ndrrescue.notification.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        name = "notification.outbox.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class NotificationOutboxProcessor {

    private final NotificationService notificationService;

    public NotificationOutboxProcessor(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Scheduled(
            fixedDelayString = "${notification.outbox.poll-interval-ms:5000}",
            initialDelayString = "${notification.outbox.initial-delay-ms:5000}"
    )
    public void dispatchPending() {
        notificationService.dispatchPending();
    }
}
