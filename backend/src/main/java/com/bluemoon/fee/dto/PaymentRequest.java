package com.bluemoon.fee.dto;

import java.math.BigDecimal;

public class PaymentRequest {

    private BigDecimal amount;
    private Long collectedBy;

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Long getCollectedBy() {
        return collectedBy;
    }

    public void setCollectedBy(Long collectedBy) {
        this.collectedBy = collectedBy;
    }
}