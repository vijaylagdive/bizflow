package com.bizflow.dashboard;

import java.math.BigDecimal;

public record DashboardSummary(BigDecimal availableCash, BigDecimal totalReceivables, BigDecimal totalPayables,
		BigDecimal stockValue) {
}
