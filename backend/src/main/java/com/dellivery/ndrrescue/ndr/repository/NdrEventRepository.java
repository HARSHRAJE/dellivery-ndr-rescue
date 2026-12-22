package com.dellivery.ndrrescue.ndr.repository;

import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface NdrEventRepository extends JpaRepository<NdrEventEntity, Long> {

    Optional<NdrEventEntity> findByTmsNdrId(String tmsNdrId);

    @EntityGraph(attributePaths = "shipment")
    Page<NdrEventEntity> findByStatus(String status, Pageable pageable);

    @EntityGraph(attributePaths = "shipment")
    Page<NdrEventEntity> findAllBy(Pageable pageable);
}
