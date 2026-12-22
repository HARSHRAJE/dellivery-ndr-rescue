package com.dellivery.ndrrescue.ingestion.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class TmsNdrPageTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void mapsTheTmsSnakeCaseResponse() {
        String json = """
                {
                  "data": [{
                    "ndr_id": "ndr-1",
                    "awb": "awb-1",
                    "brand": "brand",
                    "reason_code": "CUSTOMER_NOT_REACHABLE",
                    "courier_remark": "not reachable",
                    "attempt_no": 2,
                    "attempted_at": "2026-01-01T10:00:00Z",
                    "payment_mode": "COD",
                    "cod_amount": 120.5,
                    "customer": {
                      "name": "Customer",
                      "phone": "0000000000",
                      "preferred_language": "en"
                    },
                    "address": {
                      "line1": "Address",
                      "city": "City",
                      "pincode": "000000"
                    },
                    "items": [{
                      "sku": "sku-1",
                      "name": "Item",
                      "qty": 1
                    }]
                  }],
                  "page": 1,
                  "per_page": 50,
                  "total": 1,
                  "next_page": null
                }
                """;

        TmsNdrPage page = jsonMapper.readValue(json, TmsNdrPage.class);

        assertEquals(1, page.page());
        assertEquals(50, page.perPage());
        assertEquals(1, page.total());
        assertNull(page.nextPage());
        assertEquals("ndr-1", page.data().get(0).ndrId());
        assertEquals("CUSTOMER_NOT_REACHABLE", page.data().get(0).reasonCode());
        assertEquals("en", page.data().get(0).customer().preferredLanguage());
        assertEquals("120.5", page.data().get(0).codAmount().toString());
        assertEquals("1", page.data().get(0).items().get(0).qty().toString());
    }
}
