package com.dellivery.ndrrescue.ndr.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.ndr.dto.NdrDetailResponse;
import com.dellivery.ndrrescue.ndr.dto.NdrListItemResponse;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import com.dellivery.ndrrescue.shipment.repository.ShipmentRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

class NdrQueryServiceTest {

    private final NdrEventRepository ndrRepository = mock(NdrEventRepository.class);
    private final ShipmentRepository shipmentRepository = mock(ShipmentRepository.class);
    private final NdrQueryService service =
            new NdrQueryService(ndrRepository, shipmentRepository);

    @Test
    void filtersAndMapsNdrListItems() {
        ShipmentEntity shipment = shipment();
        NdrEventEntity event = ndrEvent(shipment);
        var pageable = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id"));
        when(ndrRepository.findByStatus("OPEN", pageable))
                .thenReturn(new PageImpl<>(List.of(event), pageable, 1));

        var result = service.getNdrs("OPEN", pageable);

        NdrListItemResponse item = result.getContent().get(0);
        assertEquals("ndr-1", item.ndrId());
        assertEquals("awb-1", item.awb());
        assertEquals("OPEN", item.status());
        assertEquals("customer", item.customerName());
        verify(ndrRepository).findByStatus("OPEN", pageable);
        verifyNoInteractions(shipmentRepository);
    }

    @Test
    void mapsNdrDetailsAndUnquotesStoredJsonStrings() {
        NdrEventEntity event = ndrEvent(shipment());
        event.setAttemptedAtJson("\"2025-01-02T03:04:05Z\"");
        when(ndrRepository.findByTmsNdrId("ndr-1")).thenReturn(Optional.of(event));

        NdrDetailResponse response = service.getNdr("ndr-1");

        assertEquals("2025-01-02T03:04:05Z", response.attemptedAt());
        assertEquals("12.50", response.codAmount());
        assertEquals("customer", response.customerName());
        assertEquals("phone", response.customerPhone());
    }

    @Test
    void returnsNotFoundForUnknownNdrAndShipment() {
        when(ndrRepository.findByTmsNdrId("missing")).thenReturn(Optional.empty());
        when(shipmentRepository.findByAwb("missing")).thenReturn(Optional.empty());

        assertThrows(NdrNotFoundException.class, () -> service.getNdr("missing"));
        assertThrows(NdrNotFoundException.class, () -> service.getShipment("missing"));
    }

    private ShipmentEntity shipment() {
        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("awb-1");
        shipment.setBrand("brand");
        shipment.setCustomerName("customer");
        shipment.setCustomerPhone("phone");
        shipment.setPreferredLanguage("en");
        shipment.setPaymentMode("COD");
        shipment.setCodAmountJson("12.50");
        shipment.setAddressLine1("address");
        shipment.setCity("city");
        shipment.setPincode("123456");
        return shipment;
    }

    private NdrEventEntity ndrEvent(ShipmentEntity shipment) {
        NdrEventEntity event = new NdrEventEntity();
        event.setTmsNdrId("ndr-1");
        event.setShipment(shipment);
        event.setReasonCode("CUSTOMER_NOT_REACHABLE");
        event.setCourierRemark("remark");
        event.setAttemptNo(1);
        event.setStatus("OPEN");
        return event;
    }
}
