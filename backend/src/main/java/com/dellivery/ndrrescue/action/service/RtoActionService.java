package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.RtoRequest;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import org.springframework.stereotype.Service;

@Service
public class RtoActionService {

    private static final String CUSTOMER_REQUEST_REASON = "Customer requested return";

    private final TmsClient tmsClient;

    public RtoActionService(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    public String execute(String awb, String idempotencyKey) {
        return tmsClient.postRto(
                awb,
                new RtoRequest(CUSTOMER_REQUEST_REASON),
                idempotencyKey
        );
    }
}
