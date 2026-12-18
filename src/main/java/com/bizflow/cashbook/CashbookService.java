package com.bizflow.cashbook;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.bizflow.account.Account;
import com.bizflow.account.AccountRepository;
import com.bizflow.common.PageResponse;
import com.bizflow.customer.CustomerRepository;
import com.bizflow.paymentparty.PaymentParty;
import com.bizflow.paymentparty.PaymentPartyRepository;
import com.bizflow.purchaseorder.PurchasePostingService;
import com.bizflow.salesorder.SalePostingService;
import com.bizflow.vendor.VendorRepository;

import jakarta.persistence.criteria.Predicate;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@Transactional
public class CashbookService {

	private static final String TYPE_PAYMENT = "payment";
	private static final String TYPE_RECEIPT = "receipt";
	private static final String FROM_OTHER = "other";
	private static final String SOURCE_VENDOR = "vendor";
	private static final String SOURCE_CUSTOMER = "customer";
	private static final String SOURCE_PAYMENT_PARTY = "paymentParty";

	private final CashbookRepository cashbookRepository;
	private final AccountRepository accountRepository;
	private final PurchasePostingService purchasePostingService;
	private final SalePostingService salePostingService;
	private final VendorRepository vendorRepository;
	private final CustomerRepository customerRepository;
	private final PaymentPartyRepository paymentPartyRepository;

	public CashbookService(CashbookRepository cashbookRepository, AccountRepository accountRepository,
			PurchasePostingService purchasePostingService, SalePostingService salePostingService,
			VendorRepository vendorRepository, CustomerRepository customerRepository,
			PaymentPartyRepository paymentPartyRepository) {
		this.cashbookRepository = cashbookRepository;
		this.accountRepository = accountRepository;
		this.purchasePostingService = purchasePostingService;
		this.salePostingService = salePostingService;
		this.vendorRepository = vendorRepository;
		this.customerRepository = customerRepository;
		this.paymentPartyRepository = paymentPartyRepository;
	}

	public PageResponse<CashbookEntry> list(Long accountId, String transactionType, String fromTo, LocalDate fromDate,
			LocalDate toDate, Pageable pageable) {
		String type = normalize(transactionType);
		if (!type.isEmpty() && !TYPE_PAYMENT.equals(type) && !TYPE_RECEIPT.equals(type)) {
			throw new ResponseStatusException(BAD_REQUEST, "transactionType must be payment or receipt");
		}
		String party = fromTo == null ? "" : fromTo.trim();
		Specification<CashbookEntry> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (accountId != null) {
				predicates.add(cb.equal(root.get("accountId"), accountId));
			}
			if (!type.isEmpty()) {
				predicates.add(cb.equal(root.get("transactionType"), type));
			}
			if (!party.isEmpty()) {
				predicates.add(cb.like(cb.lower(root.get("fromTo")), likeContains(party), '\\'));
			}
			if (fromDate != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("entryDate"), fromDate));
			}
			if (toDate != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("entryDate"), toDate));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return PageResponse.from(cashbookRepository.findAll(spec, pageable));
	}

	@Transactional(readOnly = true)
	public CashbookBalance availableCash() {
		BigDecimal balance = cashbookRepository.findFirstByOrderByEntryDateDescIdDesc()
				.map(CashbookEntry::getBalance)
				.orElse(BigDecimal.ZERO);
		return new CashbookBalance(balance != null ? balance : BigDecimal.ZERO);
	}

	public CashbookEntry get(Long id) {
		return cashbookRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Cashbook entry not found"));
	}

	public CashbookEntry create(CashbookRequest request) {
		CashbookEntry entry = new CashbookEntry();
		applyRequest(entry, request);
		CashbookEntry saved = cashbookRepository.save(entry);
		recalculateBalances();
		applyLedger(saved);
		return cashbookRepository.findById(saved.getId()).orElse(saved);
	}

	public CashbookEntry update(Long id, CashbookRequest request) {
		CashbookEntry entry = get(id);
		clearLedger(entry);
		applyRequest(entry, request);
		cashbookRepository.save(entry);
		recalculateBalances();
		applyLedger(entry);
		return cashbookRepository.findById(id).orElse(entry);
	}

	public void delete(Long id) {
		CashbookEntry entry = get(id);
		clearLedger(entry);
		cashbookRepository.delete(entry);
		recalculateBalances();
	}

	private void applyRequest(CashbookEntry entry, CashbookRequest request) {
		String transactionType = normalize(request.getTransactionType());
		if (!TYPE_PAYMENT.equals(transactionType) && !TYPE_RECEIPT.equals(transactionType)) {
			throw new ResponseStatusException(BAD_REQUEST, "transactionType must be payment or receipt");
		}
		String fromTo = request.getFromTo().trim();
		if (!isOther(fromTo) && request.getPartyId() == null) {
			throw new ResponseStatusException(BAD_REQUEST, "partyId is required");
		}
		Account account = accountRepository.findById(request.getAccountId())
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Account not found"));
		entry.setEntryDate(request.getDate());
		entry.setTransactionType(transactionType);
		entry.setAccountId(account.getAccountId());
		entry.setAccount(account.getName());
		entry.setFromTo(fromTo);
		entry.setPartyId(isOther(fromTo) ? null : request.getPartyId());
		entry.setPartySource(isOther(fromTo) ? null : partySource(request, transactionType));
		entry.setAmount(request.getAmount());
		entry.setRemark(request.getRemark());
	}

	private void applyLedger(CashbookEntry entry) {
		LedgerParty party = ledgerParty(entry);
		if (party == null) {
			return;
		}
		boolean payment = TYPE_PAYMENT.equals(entry.getTransactionType());
		if (party.vendor()) {
			if (payment) {
				purchasePostingService.recordPayment(entry.getEntryDate(), party.id(), party.name(), entry.getAmount(),
						entry.getId());
			}
			else {
				purchasePostingService.recordReceipt(entry.getEntryDate(), party.id(), party.name(), entry.getAmount(),
						entry.getId());
			}
			return;
		}
		if (payment) {
			salePostingService.recordPayment(entry.getEntryDate(), party.id(), party.name(), entry.getAmount(),
					entry.getId());
		}
		else {
			salePostingService.recordReceipt(entry.getEntryDate(), party.id(), party.name(), entry.getAmount(),
					entry.getId());
		}
	}

	private void clearLedger(CashbookEntry entry) {
		purchasePostingService.reverseCashbookPayment(entry.getId(), entry.getPartyId());
		salePostingService.reverseCashbookReceipt(entry.getId(), entry.getPartyId());
	}

	private String partySource(CashbookRequest request, String transactionType) {
		String source = request.getPartySource() == null ? "" : request.getPartySource().trim();
		if (SOURCE_VENDOR.equals(source) || SOURCE_CUSTOMER.equals(source) || SOURCE_PAYMENT_PARTY.equals(source)) {
			return source;
		}
		return TYPE_PAYMENT.equals(transactionType) ? SOURCE_VENDOR : SOURCE_CUSTOMER;
	}

	private LedgerParty ledgerParty(CashbookEntry entry) {
		if (entry.getPartyId() == null || isOther(entry.getFromTo())) {
			return null;
		}
		String source = entry.getPartySource();
		if (source == null || source.isBlank()) {
			source = TYPE_PAYMENT.equals(entry.getTransactionType()) ? SOURCE_VENDOR : SOURCE_CUSTOMER;
		}
		if (SOURCE_VENDOR.equals(source)) {
			return new LedgerParty(true, entry.getPartyId(), entry.getFromTo());
		}
		if (SOURCE_CUSTOMER.equals(source)) {
			return new LedgerParty(false, entry.getPartyId(), entry.getFromTo());
		}
		if (!SOURCE_PAYMENT_PARTY.equals(source)) {
			return null;
		}
		PaymentParty party = paymentPartyRepository.findById(entry.getPartyId()).orElse(null);
		if (party == null) {
			return null;
		}
		if ("Vendor".equalsIgnoreCase(party.getPartyType())) {
			return vendorRepository.findFirstByNameIgnoreCase(party.getPartyName())
					.map(vendor -> new LedgerParty(true, vendor.getVendorId(), vendor.getName()))
					.orElse(null);
		}
		if ("Customer".equalsIgnoreCase(party.getPartyType())) {
			return customerRepository.findFirstByNameIgnoreCase(party.getPartyName())
					.map(customer -> new LedgerParty(false, customer.getCustomerId(), customer.getName()))
					.orElse(null);
		}
		return null;
	}

	private record LedgerParty(boolean vendor, Long id, String name) {
	}

	private static boolean isOther(String fromTo) {
		return FROM_OTHER.equalsIgnoreCase(fromTo);
	}

	private void recalculateBalances() {
		List<CashbookEntry> entries = cashbookRepository.findAllByOrderByEntryDateAscIdAsc();
		BigDecimal running = BigDecimal.ZERO;
		for (CashbookEntry entry : entries) {
			BigDecimal amount = entry.getAmount() != null ? entry.getAmount() : BigDecimal.ZERO;
			if (TYPE_RECEIPT.equals(entry.getTransactionType())) {
				running = running.add(amount);
			}
			else {
				running = running.subtract(amount);
			}
			entry.setBalance(running);
		}
		cashbookRepository.saveAll(entries);
	}

	private static String normalize(String value) {
		return value == null ? "" : value.trim().toLowerCase();
	}

	private static String likeContains(String value) {
		String escaped = value.toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
		return "%" + escaped + "%";
	}

}
