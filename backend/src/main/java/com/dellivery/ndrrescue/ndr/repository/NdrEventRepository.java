package com.dellivery.ndrrescue.ndr.repository;

import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface NdrEventRepository extends JpaRepository<NdrEventEntity, Long> {

    Optional<NdrEventEntity> findByTmsNdrId(String tmsNdrId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ndr from NdrEventEntity ndr where ndr.tmsNdrId = :ndrId")
    Optional<NdrEventEntity> findByTmsNdrIdForUpdate(@Param("ndrId") String ndrId);

    @EntityGraph(attributePaths = "shipment")
    Page<NdrEventEntity> findByStatus(String status, Pageable pageable);

    @EntityGraph(attributePaths = "shipment")
    Page<NdrEventEntity> findAllBy(Pageable pageable);
}
