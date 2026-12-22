package com.dellivery.ndrrescue.tms.controller;

import com.dellivery.ndrrescue.tms.service.TmsService;
import tools.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tms")
public class TmsController {

    private final TmsService tmsService;

    public TmsController(TmsService tmsService) {
        this.tmsService = tmsService;
    }

    @GetMapping("/ndr")
    public JsonNode getNdrs(
            @RequestParam(defaultValue = "1") int page
    ) {
        return tmsService.fetchOpenNdrs(page);
    }

    @GetMapping("/shipments/{awb}")
    public JsonNode getShipment(@PathVariable String awb) {
        return tmsService.fetchShipment(awb);
    }
}
