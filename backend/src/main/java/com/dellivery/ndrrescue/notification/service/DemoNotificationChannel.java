package com.dellivery.ndrrescue.notification.service;

import java.net.URI;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DemoNotificationChannel implements NotificationChannel {

    private static final Logger logger =
            LoggerFactory.getLogger(DemoNotificationChannel.class);

    @Override
    public void deliverCustomerChatLink(UUID notificationId, String chatUrl) {
        URI uri = URI.create(chatUrl);
        if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) {
            throw new IllegalArgumentException("Customer chat URL must use HTTP or HTTPS");
        }
        logger.info("Demo customer chat link is ready for OPS; notificationId={}", notificationId);
    }
}
