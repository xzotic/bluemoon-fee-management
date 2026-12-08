package com.bluemoon.extras.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** One tier of a price list. It prices the quantities in (fromQty, toQty]; a null toQty means "and above". */
@Entity
@Table(name = "utility_tariffs")
public class UtilityTariff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "utility_type", nullable = false, length = 30)
    private String utilityType;

    @Column(name = "tier_no", nullable = false)
    private Integer tierNo;

    @Column(name = "from_qty", nullable = false, precision = 12, scale = 2)
    private BigDecimal fromQty;

    @Column(name = "to_qty", precision = 12, scale = 2)
    private BigDecimal toQty;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    public Long getId() { return id; }
    public String getUtilityType() { return utilityType; }
    public void setUtilityType(String utilityType) { this.utilityType = utilityType; }
    public Integer getTierNo() { return tierNo; }
    public void setTierNo(Integer tierNo) { this.tierNo = tierNo; }
    public BigDecimal getFromQty() { return fromQty; }
    public void setFromQty(BigDecimal fromQty) { this.fromQty = fromQty; }
    public BigDecimal getToQty() { return toQty; }
    public void setToQty(BigDecimal toQty) { this.toQty = toQty; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
}
