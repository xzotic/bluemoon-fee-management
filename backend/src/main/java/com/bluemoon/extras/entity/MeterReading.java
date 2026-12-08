package com.bluemoon.extras.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One household's meter reading for one utility and one month. {@code amount} is the bill
 * (tiers + VAT + environment fee) computed from the price list at the time of saving.
 */
@Entity
@Table(name = "meter_readings")
public class MeterReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    /** ELECTRICITY or WATER. */
    @Column(name = "utility_type", nullable = false, length = 30)
    private String utilityType;

    /** yyyy-MM, the same format the fee module uses. */
    @Column(name = "billing_cycle", nullable = false, length = 7)
    private String billingCycle;

    @Column(name = "previous_index", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousIndex;

    @Column(name = "current_index", nullable = false, precision = 12, scale = 2)
    private BigDecimal currentIndex;

    @Column(name = "consumption", nullable = false, precision = 12, scale = 2)
    private BigDecimal consumption;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public Long getHouseholdId() { return householdId; }
    public void setHouseholdId(Long householdId) { this.householdId = householdId; }
    public String getUtilityType() { return utilityType; }
    public void setUtilityType(String utilityType) { this.utilityType = utilityType; }
    public String getBillingCycle() { return billingCycle; }
    public void setBillingCycle(String billingCycle) { this.billingCycle = billingCycle; }
    public BigDecimal getPreviousIndex() { return previousIndex; }
    public void setPreviousIndex(BigDecimal previousIndex) { this.previousIndex = previousIndex; }
    public BigDecimal getCurrentIndex() { return currentIndex; }
    public void setCurrentIndex(BigDecimal currentIndex) { this.currentIndex = currentIndex; }
    public BigDecimal getConsumption() { return consumption; }
    public void setConsumption(BigDecimal consumption) { this.consumption = consumption; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
