package com.dellivery.ndrrescue.ndr.entity;

import com.dellivery.ndrrescue.shipment.entity.ShipmentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "ndr_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_ndr_events_tms_ndr_id",
                columnNames = "tms_ndr_id"
        )
)
public class NdrEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tms_ndr_id", nullable = false, length = 128)
    private String tmsNdrId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    private ShipmentEntity shipment;

    @Column(name = "reason_code")
    private String reasonCode;

    @Column(name = "courier_remark", columnDefinition = "text")
    private String courierRemark;

    @Column(name = "attempt_no")
    private Integer attemptNo;

    @Column(name = "attempted_at_json", columnDefinition = "text")
    private String attemptedAtJson;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    public NdrEventEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getTmsNdrId() {
        return tmsNdrId;
    }

    public void setTmsNdrId(String tmsNdrId) {
        this.tmsNdrId = tmsNdrId;
    }

    public ShipmentEntity getShipment() {
        return shipment;
    }

    public void setShipment(ShipmentEntity shipment) {
        this.shipment = shipment;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public void setReasonCode(String reasonCode) {
        this.reasonCode = reasonCode;
    }

    public String getCourierRemark() {
        return courierRemark;
    }

    public void setCourierRemark(String courierRemark) {
        this.courierRemark = courierRemark;
    }

    public Integer getAttemptNo() {
        return attemptNo;
    }

    public void setAttemptNo(Integer attemptNo) {
        this.attemptNo = attemptNo;
    }

    public String getAttemptedAtJson() {
        return attemptedAtJson;
    }

    public void setAttemptedAtJson(String attemptedAtJson) {
        this.attemptedAtJson = attemptedAtJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
