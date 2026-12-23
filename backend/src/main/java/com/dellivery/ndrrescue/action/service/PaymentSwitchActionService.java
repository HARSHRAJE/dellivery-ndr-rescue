package com.dellivery.ndrrescue.action.service;

import com.dellivery.ndrrescue.action.dto.PaymentSwitchRequest;
import com.dellivery.ndrrescue.tms.client.TmsClient;
import org.springframework.stereotype.Service;

@Service
public class PaymentSwitchActionService {

    private final TmsClient tmsClient;

    public PaymentSwitchActionService(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    public String execute(String awb, String idempotencyKey) {
        return tmsClient.postPaymentSwitch(
                awb,
                new PaymentSwitchRequest("prepaid"),
                idempotencyKey
        );
    }
}
