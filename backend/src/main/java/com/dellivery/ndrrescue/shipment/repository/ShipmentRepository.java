package com.dellivery.ndrrescue.shipment.repository;

import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<ShipmentEntity, Long> {

    Optional<ShipmentEntity> findByAwb(String awb);
}
