package com.dellivery.ndrrescue.ingestion.service;

import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class NdrWebhookWorkflowService {

    private final CustomerChatProvisioningService customerChatProvisioningService;

    public NdrWebhookWorkflowService(
            CustomerChatProvisioningService customerChatProvisioningService
    ) {
        this.customerChatProvisioningService = customerChatProvisioningService;
    }

    @Async("ndrWebhookTaskExecutor")
    public void provisionCustomerChat(String ndrId) {
        customerChatProvisioningService.provisionForNdr(ndrId);
    }
}
