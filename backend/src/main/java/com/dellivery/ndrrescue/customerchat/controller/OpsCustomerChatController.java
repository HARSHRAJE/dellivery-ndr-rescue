package com.dellivery.ndrrescue.customerchat.controller;

import com.dellivery.ndrrescue.customerchat.dto.CustomerChatLinkInfoResponse;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import com.dellivery.ndrrescue.notification.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ops/customer-chat-links")
public class OpsCustomerChatController {

    private final NotificationService notificationService;
    private final CustomerChatProvisioningService provisioningService;

    public OpsCustomerChatController(
            NotificationService notificationService,
            CustomerChatProvisioningService provisioningService
    ) {
        this.notificationService = notificationService;
        this.provisioningService = provisioningService;
    }

    @GetMapping("/conversations/{conversationId}")
    public CustomerChatLinkInfoResponse getForConversation(
            @PathVariable Long conversationId
    ) {
        provisioningService.ensureForConversation(conversationId);
        return notificationService.getCustomerChatInfo(conversationId);
    }
}
