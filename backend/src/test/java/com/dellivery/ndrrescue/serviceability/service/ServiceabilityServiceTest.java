package com.dellivery.ndrrescue.serviceability.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dellivery.ndrrescue.serviceability.dto.ServiceabilityResponse;
import com.dellivery.ndrrescue.serviceability.dto.UpdateServiceabilityRequest;
import com.dellivery.ndrrescue.serviceability.entity.PincodeServiceability;
import com.dellivery.ndrrescue.serviceability.enums.ServiceabilityStatus;
import com.dellivery.ndrrescue.serviceability.repository.PincodeServiceabilityRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ServiceabilityServiceTest {

    private final PincodeServiceabilityRepository repository =
            mock(PincodeServiceabilityRepository.class);
    private final ServiceabilityService service = new ServiceabilityService(repository);

    @Test
    void returnsCarrierRecordsAndUnknownWhenNoDataExists() {
        PincodeServiceability seeded = record("411001", "DEMO_COURIER", true, true, true);
        when(repository.findAllByPincodeOrderByCarrierCodeAsc("411001"))
                .thenReturn(List.of(seeded));

        List<ServiceabilityResponse> records = service.checkAll("411001");
        List<ServiceabilityResponse> unknown = service.checkAll("600001");

        assertEquals(ServiceabilityStatus.SERVICEABLE, records.get(0).status());
        assertEquals("DEMO_SEED", records.get(0).source());
        assertEquals(ServiceabilityStatus.UNKNOWN, unknown.get(0).status());
        assertNull(unknown.get(0).carrierCode());
        assertEquals("NO_DATA", unknown.get(0).source());
    }

    @Test
    void internalLookupTreatsMissingOrMalformedPincodesAsUnknown() {
        ServiceabilityResponse result = service.checkForDelivery("123", "DEMO_COURIER");

        assertEquals(ServiceabilityStatus.UNKNOWN, result.status());
        assertEquals("NO_DATA", result.source());
        verify(repository, never()).findByPincodeAndCarrierCode("123", "DEMO_COURIER");
    }

    @Test
    void updatesOrCreatesOpsManagedRecordsWithNormalizedKeys() {
        when(repository.findByPincodeAndCarrierCode("600001", "DEMO_COURIER"))
                .thenReturn(Optional.empty());
        when(repository.saveAndFlush(
                org.mockito.ArgumentMatchers.any(PincodeServiceability.class)
        ))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ServiceabilityResponse result = service.update(
                " 600001 ",
                "demo_courier",
                new UpdateServiceabilityRequest(true, true, false)
        );

        assertEquals("600001", result.pincode());
        assertEquals("DEMO_COURIER", result.carrierCode());
        assertEquals(ServiceabilityStatus.SERVICEABLE, result.status());
        assertTrue(result.codAvailable());
        assertFalse(result.prepaidAvailable());
        assertEquals("OPS_MANAGED", result.source());
    }

    @Test
    void rejectsInvalidInputsAndUnserviceablePaymentModes() {
        ResponseStatusException invalidPincode = assertThrows(
                ResponseStatusException.class,
                () -> service.checkAll("123")
        );
        assertEquals(HttpStatus.BAD_REQUEST, invalidPincode.getStatusCode());

        ResponseStatusException invalidCombination = assertThrows(
                ResponseStatusException.class,
                () -> service.update(
                        "600001",
                        "DEMO_COURIER",
                        new UpdateServiceabilityRequest(false, true, false)
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, invalidCombination.getStatusCode());
        verify(repository, never()).saveAndFlush(org.mockito.ArgumentMatchers.any());
    }

    private PincodeServiceability record(
            String pincode,
            String carrierCode,
            boolean serviceable,
            boolean codAvailable,
            boolean prepaidAvailable
    ) {
        PincodeServiceability record = new PincodeServiceability();
        record.setPincode(pincode);
        record.setCarrierCode(carrierCode);
        record.setServiceable(serviceable);
        record.setCodAvailable(codAvailable);
        record.setPrepaidAvailable(prepaidAvailable);
        record.setSource("DEMO_SEED");
        return record;
    }
}
