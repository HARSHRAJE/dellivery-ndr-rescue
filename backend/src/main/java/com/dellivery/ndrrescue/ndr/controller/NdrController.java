package com.dellivery.ndrrescue.ndr.controller;

import com.dellivery.ndrrescue.ndr.dto.NdrDetailResponse;
import com.dellivery.ndrrescue.ndr.dto.NdrListItemResponse;
import com.dellivery.ndrrescue.ndr.service.NdrQueryService;
import com.dellivery.ndrrescue.shipment.dto.ShipmentResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class NdrController {

    private final NdrQueryService queryService;

    public NdrController(NdrQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/ndr")
    public ResponseEntity<Page<NdrListItemResponse>> getNdrs(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid pagination parameters"
            );
        }

        var pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "id")
        );
        return ResponseEntity.ok(queryService.getNdrs(status, pageable));
    }

    @GetMapping("/ndr/{ndrId}")
    public ResponseEntity<NdrDetailResponse> getNdr(@PathVariable String ndrId) {
        return ResponseEntity.ok(queryService.getNdr(ndrId));
    }

    @GetMapping("/shipments/{awb}")
    public ResponseEntity<ShipmentResponse> getShipment(@PathVariable String awb) {
        return ResponseEntity.ok(queryService.getShipment(awb));
    }
}
