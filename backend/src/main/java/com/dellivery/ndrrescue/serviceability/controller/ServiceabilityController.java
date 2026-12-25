package com.dellivery.ndrrescue.serviceability.controller;

import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.dto.UpdateServiceabilityRequest;
import com.dellivery.ndrrescue.serviceability.service.ServiceabilityService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ServiceabilityController {

    private final ServiceabilityService service;

    public ServiceabilityController(ServiceabilityService service) {
        this.service = service;
    }

    @GetMapping("/serviceability/{pincode}")
    public ResponseEntity<List<ServiceabilityResponse>> checkAll(
            @PathVariable String pincode
    ) {
        return ResponseEntity.ok(service.checkAll(pincode));
    }

    @GetMapping("/serviceability/{pincode}/{carrierCode}")
    public ResponseEntity<ServiceabilityResponse> check(
            @PathVariable String pincode,
            @PathVariable String carrierCode
    ) {
        return ResponseEntity.ok(service.check(pincode, carrierCode));
    }

    @PutMapping("/ops/serviceability/{pincode}/{carrierCode}")
    public ResponseEntity<ServiceabilityResponse> update(
            @PathVariable String pincode,
            @PathVariable String carrierCode,
            @Valid @RequestBody UpdateServiceabilityRequest request
    ) {
        return ResponseEntity.ok(service.update(pincode, carrierCode, request));
    }
}
