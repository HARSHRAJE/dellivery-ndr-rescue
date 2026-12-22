package com.dellivery.ndrrescue.ndr.service;

import com.dellivery.ndrrescue.ndr.dto.NdrDetailResponse;
import com.dellivery.ndrrescue.ndr.dto.NdrListItemResponse;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import com.dellivery.ndrrescue.shipment.dto.ShipmentResponse;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import com.dellivery.ndrrescue.shipment.repository.ShipmentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class NdrQueryService {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private final NdrEventRepository ndrRepository;
    private final ShipmentRepository shipmentRepository;

    public NdrQueryService(
            NdrEventRepository ndrRepository,
            ShipmentRepository shipmentRepository
    ) {
        this.ndrRepository = ndrRepository;
        this.shipmentRepository = shipmentRepository;
    }

    @Transactional(readOnly = true)
    public Page<NdrListItemResponse> getNdrs(String status, Pageable pageable) {
        Page<NdrEventEntity> events =
                status == null || status.isBlank()
                        ? ndrRepository.findAllBy(pageable)
                        : ndrRepository.findByStatus(status, pageable);

        return events.map(this::toListResponse);
    }

    @Transactional(readOnly = true)
    public NdrDetailResponse getNdr(String ndrId) {
        NdrEventEntity ndr = ndrRepository.findByTmsNdrId(ndrId)
                .orElseThrow(() -> new NdrNotFoundException("NDR not found"));
        ShipmentEntity shipment = ndr.getShipment();

        return new NdrDetailResponse(
                ndr.getTmsNdrId(),
                shipment.getAwb(),
                shipment.getBrand(),
                ndr.getReasonCode(),
                ndr.getCourierRemark(),
                ndr.getAttemptNo(),
                displayJsonValue(ndr.getAttemptedAtJson()),
                ndr.getStatus(),
                shipment.getCustomerName(),
                shipment.getCustomerPhone(),
                shipment.getPreferredLanguage(),
                shipment.getPaymentMode(),
                displayJsonValue(shipment.getCodAmountJson()),
                shipment.getAddressLine1(),
                shipment.getCity(),
                shipment.getPincode()
        );
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getShipment(String awb) {
        ShipmentEntity shipment = shipmentRepository.findByAwb(awb)
                .orElseThrow(() -> new NdrNotFoundException("Shipment not found"));

        return new ShipmentResponse(
                shipment.getAwb(),
                shipment.getBrand(),
                shipment.getCustomerName(),
                shipment.getCustomerPhone(),
                shipment.getPreferredLanguage(),
                shipment.getPaymentMode(),
                displayJsonValue(shipment.getCodAmountJson()),
                shipment.getAddressLine1(),
                shipment.getCity(),
                shipment.getPincode()
        );
    }

    private NdrListItemResponse toListResponse(NdrEventEntity ndr) {
        ShipmentEntity shipment = ndr.getShipment();
        return new NdrListItemResponse(
                ndr.getTmsNdrId(),
                shipment.getAwb(),
                shipment.getBrand(),
                ndr.getReasonCode(),
                ndr.getAttemptNo(),
                shipment.getPaymentMode(),
                ndr.getStatus(),
                shipment.getCustomerName(),
                shipment.getCity(),
                shipment.getPincode()
        );
    }

    private String displayJsonValue(String serializedValue) {
        if (serializedValue == null) {
            return null;
        }

        JsonNode value = JSON_MAPPER.readTree(serializedValue);
        if (value == null) {
            throw new IllegalStateException("Stored JSON value is empty");
        }
        if (value.isNull()) {
            return null;
        }
        return value.isString() ? value.stringValue() : serializedValue;
    }
}
