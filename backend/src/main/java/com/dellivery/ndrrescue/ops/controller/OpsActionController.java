package com.dellivery.ndrrescue.ops.controller;

import com.dellivery.ndrrescue.ops.dto.OpsUnknownActionResponse;
import com.dellivery.ndrrescue.ops.service.OpsActionService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ops/actions")
public class OpsActionController {

    private final OpsActionService opsActionService;

    public OpsActionController(OpsActionService opsActionService) {
        this.opsActionService = opsActionService;
    }

    @GetMapping("/unknown")
    public List<OpsUnknownActionResponse> getUnknownActions() {
        return opsActionService.getUnknownActions();
    }

    @PostMapping("/{actionId}/reconcile")
    public OpsUnknownActionResponse reconcile(@PathVariable Long actionId) {
        return opsActionService.reconcile(actionId);
    }
}
