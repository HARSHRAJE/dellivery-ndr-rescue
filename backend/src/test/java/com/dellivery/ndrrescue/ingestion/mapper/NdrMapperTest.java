package com.dellivery.ndrrescue.ingestion.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dellivery.ndrrescue.ingestion.dto.TmsAddressDto;
import com.dellivery.ndrrescue.ingestion.dto.TmsCustomerDto;
import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import java.util.List;
import org.junit.jupiter.api.Test;

class NdrMapperTest {

    private final NdrMapper mapper = new NdrMapper();

    @Test
    void preservesExistingShipmentFieldsWhenSourceOmitsThem() {
        ShipmentEntity shipment = new ShipmentEntity();
        shipment.setAwb("awb-1");
        shipment.setCustomerName("Existing name");
        shipment.setCustomerPhone("Existing phone");

        TmsNdrDto source = new TmsNdrDto(
                "ndr-1",
                "awb-1",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new TmsCustomerDto(null, null, null),
                new TmsAddressDto(null, null, null),
                List.of()
        );

        mapper.updateShipment(source, shipment);

        assertEquals("Existing name", shipment.getCustomerName());
        assertEquals("Existing phone", shipment.getCustomerPhone());
    }

    @Test
    void preservesExistingNdrStatusDuringUpdates() {
        NdrEventEntity event = new NdrEventEntity();
        event.setStatus("RESOLVED");

        TmsNdrDto source = new TmsNdrDto(
                "ndr-1", "awb-1", null, null, null, null, null, null, null, null, null, null
        );

        mapper.updateNdrEvent(source, new ShipmentEntity(), event);

        assertEquals("RESOLVED", event.getStatus());
    }
}
