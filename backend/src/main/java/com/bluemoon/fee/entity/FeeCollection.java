package com.bluemoon.fee.entity;

import com.bluemoon.resident.entity.Household;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** What one household owes for one fee item, and how much of it has been paid so far. */
@Entity
@Table(name = "fee_collections")
public class FeeCollection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fee_item_id", nullable = false)
    private FeeItem feeItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(name = "amount_due", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountDue;

    @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountPaid = BigDecimal.ZERO;

    /** UNPAID, PARTIAL or PAID. */
    @Column(nullable = false, length = 20)
    private String status = "UNPAID";

    /** Time of the most recent payment. */
    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    /** User id of whoever recorded the most recent payment. */
    @Column(name = "collected_by")
    private Long collectedBy;

    public Long getId() { return id; }
    public FeeItem getFeeItem() { return feeItem; }
    public void setFeeItem(FeeItem feeItem) { this.feeItem = feeItem; }
    public Household getHousehold() { return household; }
    public void setHousehold(Household household) { this.household = household; }
    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }
    public BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public Long getCollectedBy() { return collectedBy; }
    public void setCollectedBy(Long collectedBy) { this.collectedBy = collectedBy; }
}
