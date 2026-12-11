package com.bizflow.purchaseorder;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class PurchaseOrderItemRequest {

	@NotNull
	private Long productId;

	@NotNull
	private BigDecimal qty;

	@Size(max = 30)
	private String unit;

	@NotNull
	private BigDecimal rate;

	private BigDecimal rateExcludingGst;

	private BigDecimal discount;

	private BigDecimal totalAmount;

	private BigDecimal gstPercent;

	public Long getProductId() {
		return productId;
	}

	public void setProductId(Long productId) {
		this.productId = productId;
	}

	public BigDecimal getQty() {
		return qty;
	}

	public void setQty(BigDecimal qty) {
		this.qty = qty;
	}

	public String getUnit() {
		return unit;
	}

	public void setUnit(String unit) {
		this.unit = unit;
	}

	public BigDecimal getRate() {
		return rate;
	}

	public void setRate(BigDecimal rate) {
		this.rate = rate;
	}

	public BigDecimal getRateExcludingGst() {
		return rateExcludingGst;
	}

	public void setRateExcludingGst(BigDecimal rateExcludingGst) {
		this.rateExcludingGst = rateExcludingGst;
	}

	public BigDecimal getDiscount() {
		return discount;
	}

	public void setDiscount(BigDecimal discount) {
		this.discount = discount;
	}

	public BigDecimal getTotalAmount() {
		return totalAmount;
	}

	public void setTotalAmount(BigDecimal totalAmount) {
		this.totalAmount = totalAmount;
	}

	public BigDecimal getGstPercent() {
		return gstPercent;
	}

	public void setGstPercent(BigDecimal gstPercent) {
		this.gstPercent = gstPercent;
	}

}
