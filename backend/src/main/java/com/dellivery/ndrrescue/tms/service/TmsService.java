package com.dellivery.ndrrescue.tms.service;

import com.dellivery.ndrrescue.tms.client.TmsClient;
import tools.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;

@Service
public class TmsService {

    private final TmsClient tmsClient;

    public TmsService(TmsClient tmsClient) {
        this.tmsClient = tmsClient;
    }

    public JsonNode fetchOpenNdrs(int page) {
        return tmsClient.getNdrs("open", page, 50);
    }

    public JsonNode fetchShipment(String awb) {
        return tmsClient.getShipment(awb);
    }
}
