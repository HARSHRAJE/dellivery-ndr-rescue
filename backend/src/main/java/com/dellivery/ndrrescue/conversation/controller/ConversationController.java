package com.dellivery.ndrrescue.conversation.controller;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.action.dto.ConversationActionTimelineResponse;
import com.dellivery.ndrrescue.conversation.dto.ConversationMessageResponse;
import com.dellivery.ndrrescue.conversation.dto.ConversationResponse;
import com.dellivery.ndrrescue.conversation.dto.SendMessageRequest;
import com.dellivery.ndrrescue.conversation.dto.StartConversationRequest;
import com.dellivery.ndrrescue.conversation.service.ConversationService;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatProvisioningService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;
    private final CustomerChatProvisioningService customerChatProvisioningService;

    public ConversationController(
            ConversationService conversationService,
            CustomerChatProvisioningService customerChatProvisioningService
    ) {
        this.conversationService = conversationService;
        this.customerChatProvisioningService = customerChatProvisioningService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse start(
            @Valid @RequestBody StartConversationRequest request
    ) {
        return customerChatProvisioningService.provisionForNdr(request.ndrId());
    }

    @PostMapping("/{id}/messages")
    public ConversationResponse receiveMessage(
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request
    ) {
        return conversationService.receiveCustomerMessage(id, request.text());
    }

    @PostMapping("/{id}/address")
    public ConversationResponse submitCorrectedAddress(
            @PathVariable Long id,
            @Valid @RequestBody AddressCorrectionRequest request
    ) {
        return conversationService.submitCorrectedAddress(id, request);
    }

    @PostMapping("/{id}/takeover")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void takeOver(@PathVariable Long id) {
        conversationService.takeOverConversation(id);
    }

    @GetMapping("/{id}")
    public ConversationResponse getConversation(@PathVariable Long id) {
        return conversationService.getConversation(id);
    }

    @GetMapping("/{id}/messages")
    public List<ConversationMessageResponse> getMessages(@PathVariable Long id) {
        return conversationService.getMessages(id);
    }

    @GetMapping("/{id}/actions")
    public ConversationActionTimelineResponse getActions(@PathVariable Long id) {
        return conversationService.getConversationActions(id);
    }
}
