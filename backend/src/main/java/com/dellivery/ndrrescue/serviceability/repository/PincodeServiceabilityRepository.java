package com.dellivery.ndrrescue.serviceability.repository;

import com.dellivery.ndrrescue.serviceability.entity.PincodeServiceability;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PincodeServiceabilityRepository
        extends JpaRepository<PincodeServiceability, Long> {

    List<PincodeServiceability> findAllByPincodeOrderByCarrierCodeAsc(String pincode);

    Optional<PincodeServiceability> findByPincodeAndCarrierCode(
            String pincode,
            String carrierCode
    );
}
