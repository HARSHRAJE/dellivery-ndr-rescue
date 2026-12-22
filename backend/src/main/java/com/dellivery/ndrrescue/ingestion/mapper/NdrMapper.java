package com.dellivery.ndrrescue.ingestion.mapper;

import com.dellivery.ndrrescue.ingestion.dto.TmsNdrDto;
import com.dellivery.ndrrescue.ndr.entity.NdrEventEntity;
import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
public class NdrMapper {

    public void updateShipment(TmsNdrDto source, ShipmentEntity target) {
        target.setAwb(source.awb());
        setIfPresent(source.brand(), target::setBrand);
        if (source.customer() != null) {
            setIfPresent(source.customer().name(), target::setCustomerName);
            setIfPresent(source.customer().phone(), target::setCustomerPhone);
            setIfPresent(source.customer().preferredLanguage(), target::setPreferredLanguage);
        }
        setIfPresent(source.paymentMode(), target::setPaymentMode);
        setIfPresent(asJson(source.codAmount()), target::setCodAmountJson);
        if (source.address() != null) {
            setIfPresent(source.address().line1(), target::setAddressLine1);
            setIfPresent(source.address().city(), target::setCity);
            setIfPresent(source.address().pincode(), target::setPincode);
        }
    }

    public void updateNdrEvent(
            TmsNdrDto source,
            ShipmentEntity shipment,
            NdrEventEntity target
    ) {
        target.setTmsNdrId(source.ndrId());
        target.setShipment(shipment);
        setIfPresent(source.reasonCode(), target::setReasonCode);
        setIfPresent(source.courierRemark(), target::setCourierRemark);
        if (source.attemptNo() != null) {
            target.setAttemptNo(source.attemptNo());
        }
        setIfPresent(asJson(source.attemptedAt()), target::setAttemptedAtJson);
        if (target.getStatus() == null) {
            target.setStatus("OPEN");
        }
    }

    private String asJson(JsonNode value) {
        return value == null || value.isNull() ? null : value.toString();
    }

    private void setIfPresent(String value, Consumer<String> setter) {
        if (value != null && !value.isBlank()) {
            setter.accept(value);
        }
    }
}
