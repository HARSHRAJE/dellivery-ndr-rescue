package com.dellivery.ndrrescue.ingestion.service;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import com.dellivery.ndrrescue.ingestion.mapper.NdrMapper;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.ndr.repository.NdrEventRepository;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import com.dellivery.ndrrescue.shipment.repository.ShipmentRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NdrRecordUpsertService {

    private final ShipmentRepository shipmentRepository;
    private final NdrEventRepository ndrEventRepository;
    private final NdrMapper ndrMapper;

    public NdrRecordUpsertService(
            ShipmentRepository shipmentRepository,
            NdrEventRepository ndrEventRepository,
            NdrMapper ndrMapper
    ) {
        this.shipmentRepository = shipmentRepository;
        this.ndrEventRepository = ndrEventRepository;
        this.ndrMapper = ndrMapper;
    }

    @Transactional
    public UpsertResult upsert(TmsNdrDto dto) {
        if (dto == null || isBlank(dto.ndrId()) || isBlank(dto.awb())) {
            throw new InvalidNdrRecordException("NDR ID and AWB are required");
        }

        Optional<ShipmentEntity> existingShipment = shipmentRepository.findByAwb(dto.awb());
        ShipmentEntity shipment = existingShipment.orElseGet(ShipmentEntity::new);
        ndrMapper.updateShipment(dto, shipment);
        shipment = shipmentRepository.save(shipment);

        Optional<NdrEventEntity> existingNdr =
                ndrEventRepository.findByTmsNdrId(dto.ndrId());
        NdrEventEntity ndrEvent = existingNdr.orElseGet(NdrEventEntity::new);
        ndrMapper.updateNdrEvent(dto, shipment, ndrEvent);
        ndrEventRepository.save(ndrEvent);

        return new UpsertResult(existingShipment.isEmpty(), existingNdr.isEmpty());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public record UpsertResult(boolean shipmentInserted, boolean ndrInserted) {}
}
