package com.dellivery.ndrrescue.serviceability.service;

import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.dto.UpdateServiceabilityRequest;
import com.dellivery.ndrrescue.serviceability.entity.PincodeServiceability;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import com.dellivery.ndrrescue.serviceability.repository.PincodeServiceabilityRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ServiceabilityService {

    public static final String DEMO_CARRIER = "DEMO_COURIER";
    private static final String OPS_SOURCE = "OPS_MANAGED";
    private static final String PINCODE_PATTERN = "^[1-9][0-9]{5}$";
    private static final String CARRIER_PATTERN = "^[A-Z0-9_-]{1,50}$";

    private final PincodeServiceabilityRepository repository;

    public ServiceabilityService(PincodeServiceabilityRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ServiceabilityResponse> checkAll(String pincode) {
        String normalizedPincode = validatePincode(pincode);
        List<PincodeServiceability> records =
                repository.findAllByPincodeOrderByCarrierCodeAsc(normalizedPincode);

        if (records.isEmpty()) {
            return List.of(unknownResponse(normalizedPincode, null));
        }

        return records.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ServiceabilityResponse check(String pincode, String carrierCode) {
        String normalizedPincode = validatePincode(pincode);
        String normalizedCarrier = validateCarrierCode(carrierCode);
        return repository.findByPincodeAndCarrierCode(normalizedPincode, normalizedCarrier)
                .map(this::toResponse)
                .orElseGet(() -> unknownResponse(normalizedPincode, normalizedCarrier));
    }

    @Transactional(readOnly = true)
    public ServiceabilityResponse checkForDelivery(String pincode, String carrierCode) {
        String normalizedCarrier = normalizeCarrierForInternalLookup(carrierCode);
        if (!isValidPincode(pincode) || normalizedCarrier == null) {
            return unknownResponse(normalizePincodeForInternalLookup(pincode), normalizedCarrier);
        }
        return repository.findByPincodeAndCarrierCode(
                        pincode.trim(), normalizedCarrier)
                .map(this::toResponse)
                .orElseGet(() -> unknownResponse(pincode.trim(), normalizedCarrier));
    }

    @Transactional
    public ServiceabilityResponse update(
            String pincode,
            String carrierCode,
            UpdateServiceabilityRequest request
    ) {
        String normalizedPincode = validatePincode(pincode);
        String normalizedCarrier = validateCarrierCode(carrierCode);
        if (request == null
                || request.serviceable() == null
                || request.codAvailable() == null
                || request.prepaidAvailable() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Serviceability and payment availability values are required"
            );
        }
        if (!request.serviceable()
                && (request.codAvailable() || request.prepaidAvailable())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment modes cannot be enabled for an unserviceable PIN code"
            );
        }

        PincodeServiceability record = repository
                .findByPincodeAndCarrierCode(normalizedPincode, normalizedCarrier)
                .orElseGet(PincodeServiceability::new);
        record.setPincode(normalizedPincode);
        record.setCarrierCode(normalizedCarrier);
        record.setServiceable(request.serviceable());
        record.setCodAvailable(request.codAvailable());
        record.setPrepaidAvailable(request.prepaidAvailable());
        record.setSource(OPS_SOURCE);

        return toResponse(repository.saveAndFlush(record));
    }

    private String validatePincode(String pincode) {
        if (!isValidPincode(pincode)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid six-digit Indian PIN code"
            );
        }
        return pincode.trim();
    }

    private boolean isValidPincode(String pincode) {
        return pincode != null && pincode.trim().matches(PINCODE_PATTERN);
    }

    private String validateCarrierCode(String carrierCode) {
        String normalizedCarrier = normalizeCarrierForInternalLookup(carrierCode);
        if (normalizedCarrier == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid carrier code"
            );
        }
        return normalizedCarrier;
    }

    private String normalizeCarrierForInternalLookup(String carrierCode) {
        if (carrierCode == null || carrierCode.isBlank()) {
            return null;
        }
        String normalized = carrierCode.trim().toUpperCase(Locale.ROOT);
        return normalized.matches(CARRIER_PATTERN) ? normalized : null;
    }

    private String normalizePincodeForInternalLookup(String pincode) {
        return pincode == null || pincode.isBlank() ? null : pincode.trim();
    }

    private ServiceabilityResponse toResponse(PincodeServiceability record) {
        ServiceabilityStatus status = record.isServiceable()
                ? ServiceabilityStatus.SERVICEABLE
                : ServiceabilityStatus.NOT_SERVICEABLE;
        return new ServiceabilityResponse(
                record.getPincode(),
                record.getCarrierCode(),
                status,
                record.isCodAvailable(),
                record.isPrepaidAvailable(),
                record.getSource(),
                record.getUpdatedAt()
        );
    }

    private ServiceabilityResponse unknownResponse(String pincode, String carrierCode) {
        return new ServiceabilityResponse(
                pincode,
                carrierCode,
                ServiceabilityStatus.UNKNOWN,
                false,
                false,
                "NO_DATA",
                null
        );
    }
}
