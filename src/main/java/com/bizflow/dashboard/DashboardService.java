package com.bizflow.dashboard;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bizflow.cashbook.CashbookRepository;
import com.bizflow.customerledger.CustomerLedger;
import com.bizflow.customerledger.CustomerLedgerRepository;
import com.bizflow.inventory.InventoryItem;
import com.bizflow.inventory.InventoryRepository;
import com.bizflow.ledger.VendorLedger;
import com.bizflow.ledger.VendorLedgerRepository;

@Service
@Transactional(readOnly = true)
public class DashboardService {

	private final CashbookRepository cashbookRepository;
	private final CustomerLedgerRepository customerLedgerRepository;
	private final VendorLedgerRepository vendorLedgerRepository;
	private final InventoryRepository inventoryRepository;

	public DashboardService(CashbookRepository cashbookRepository, CustomerLedgerRepository customerLedgerRepository,
			VendorLedgerRepository vendorLedgerRepository, InventoryRepository inventoryRepository) {
		this.cashbookRepository = cashbookRepository;
		this.customerLedgerRepository = customerLedgerRepository;
		this.vendorLedgerRepository = vendorLedgerRepository;
		this.inventoryRepository = inventoryRepository;
	}

	public DashboardSummary summary() {
		BigDecimal availableCash = cashbookRepository.findFirstByOrderByEntryDateDescIdDesc()
				.map(entry -> nullSafe(entry.getBalance()))
				.orElse(BigDecimal.ZERO);
		BigDecimal totalReceivables = sumCustomerBalances(customerLedgerRepository.findLatestPerCustomer());
		BigDecimal totalPayables = sumVendorBalances(vendorLedgerRepository.findLatestPerVendor());
		BigDecimal stockValue = sumStock(inventoryRepository.findAll());
		return new DashboardSummary(availableCash, totalReceivables, totalPayables, stockValue);
	}

	private static BigDecimal sumCustomerBalances(List<CustomerLedger> entries) {
		BigDecimal total = BigDecimal.ZERO;
		for (CustomerLedger entry : entries) {
			total = total.add(nullSafe(entry.getBalance()));
		}
		return total;
	}

	private static BigDecimal sumVendorBalances(List<VendorLedger> entries) {
		BigDecimal total = BigDecimal.ZERO;
		for (VendorLedger entry : entries) {
			total = total.add(nullSafe(entry.getBalance()));
		}
		return total;
	}

	private static BigDecimal sumStock(List<InventoryItem> items) {
		BigDecimal total = BigDecimal.ZERO;
		for (InventoryItem item : items) {
			total = total.add(nullSafe(item.getStockValue()));
		}
		return total;
	}

	private static BigDecimal nullSafe(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

}
