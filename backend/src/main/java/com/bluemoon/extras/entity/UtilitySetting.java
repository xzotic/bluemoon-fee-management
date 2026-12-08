package com.bluemoon.extras.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Unit and surcharges of one metered utility (VAT and environment fee are percentages of the tier total). */
@Entity
@Table(name = "utility_settings")
public class UtilitySetting {

    @Id
    @Column(name = "utility_type", length = 30)
    private String utilityType;

    @Column(name = "unit", nullable = false, length = 10)
    private String unit;

    @Column(name = "vat_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal vatPercent;

    @Column(name = "env_fee_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal envFeePercent;

    @Column(name = "note", length = 255)
    private String note;

    public String getUtilityType() { return utilityType; }
    public void setUtilityType(String utilityType) { this.utilityType = utilityType; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public BigDecimal getVatPercent() { return vatPercent; }
    public void setVatPercent(BigDecimal vatPercent) { this.vatPercent = vatPercent; }
    public BigDecimal getEnvFeePercent() { return envFeePercent; }
    public void setEnvFeePercent(BigDecimal envFeePercent) { this.envFeePercent = envFeePercent; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
