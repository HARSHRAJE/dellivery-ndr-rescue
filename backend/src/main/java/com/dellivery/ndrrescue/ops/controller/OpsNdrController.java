package com.dellivery.ndrrescue.ops.controller;

import com.dellivery.ndrrescue.ops.dto.OpsNdrResponse;
import com.dellivery.ndrrescue.ops.dto.OpsPageResponse;
import com.dellivery.ndrrescue.ops.service.OpsNdrService;
import com.dellivery.ndrrescue.conversation.enums.ConversationState;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ops/ndr")
public class OpsNdrController {

    private final OpsNdrService opsNdrService;

    public OpsNdrController(OpsNdrService opsNdrService) {
        this.opsNdrService = opsNdrService;
    }

    @GetMapping
    public OpsPageResponse<OpsNdrResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) String paymentMode,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String awb,
            @RequestParam(required = false) ConversationState conversationState,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return opsNdrService.list(
                status,
                reason,
                paymentMode,
                city,
                awb,
                conversationState,
                page,
                size
        );
    }
}
