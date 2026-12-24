package com.dellivery.ndrrescue.notification.service;

import java.util.UUID;

public interface NotificationChannel {

    void deliverCustomerChatLink(UUID notificationId, String chatUrl);
}
