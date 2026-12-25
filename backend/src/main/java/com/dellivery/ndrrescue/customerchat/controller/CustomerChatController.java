package com.dellivery.ndrrescue.customerchat.controller;

import com.dellivery.ndrrescue.customerchat.dto.CustomerChatMessageResponse;
import com.dellivery.ndrrescue.customerchat.dto.CustomerChatResponse;
import com.dellivery.ndrrescue.customerchat.dto.CustomerMessageRequest;
import com.dellivery.ndrrescue.customerchat.service.CustomerChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer/chat")
public class CustomerChatController {

    private final CustomerChatService customerChatService;

    public CustomerChatController(CustomerChatService customerChatService) {
        this.customerChatService = customerChatService;
    }

    @GetMapping("/{token}")
    public CustomerChatResponse getChat(@PathVariable String token) {
        return customerChatService.getChat(token);
    }

    @GetMapping("/{token}/messages")
    public List<CustomerChatMessageResponse> getMessages(@PathVariable String token) {
        return customerChatService.getMessages(token);
    }

    @PostMapping("/{token}/messages")
    public CustomerChatResponse sendMessage(
            @PathVariable String token,
            @Valid @RequestBody CustomerMessageRequest request
    ) {
        return customerChatService.sendMessage(
                token,
                request.message(),
                request.preferredLanguage()
        );
    }
}
