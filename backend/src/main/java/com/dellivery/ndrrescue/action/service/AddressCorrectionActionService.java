package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.AddressCorrectionRequest;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import tools.jackson.databind.JsonNode;

@Service
public class AddressCorrectionActionService {

    private final TmsClient tmsClient;

    public AddressCorrectionActionService(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    public void validateServiceablePincode(String pincode) {
        final JsonNode response;
        try {
            response = tmsClient.getPincodeServiceability(pincode);
        } catch (WebClientRequestException | WebClientResponseException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "TMS pincode serviceability check failed",
                    exception
            );
        }
        Boolean serviceable = findServiceableValue(response);
        if (serviceable == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "TMS returned an invalid pincode serviceability response"
            );
        }
        if (!serviceable) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_CONTENT,
                    "The corrected address pincode is not serviceable"
            );
        }
    }

    public String execute(
            String awb,
            AddressCorrectionRequest request,
            String idempotencyKey
    ) {
        if (request == null
                || request.line1() == null || request.line1().isBlank()
                || request.city() == null || request.city().isBlank()
                || request.pincode() == null || !request.pincode().matches("\\d{6}")) {
            throw new IllegalArgumentException("Complete corrected address details are required");
        }
        return tmsClient.postAddressCorrection(awb, request, idempotencyKey);
    }

    private Boolean findServiceableValue(JsonNode response) {
        if (response == null) {
            return null;
        }
        if (response.isObject()) {
            JsonNode serviceability = response.path("serviceable");
            if (serviceability.isBoolean()) {
                return serviceability.booleanValue();
            }
            for (JsonNode value : response) {
                Boolean nested = findServiceableValue(value);
                if (nested != null) {
                    return nested;
                }
            }
        } else if (response.isArray()) {
            for (JsonNode value : response) {
                Boolean nested = findServiceableValue(value);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }
}
