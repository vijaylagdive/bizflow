package com.bizflow.cashbook;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bizflow.customer.CustomerRepository;
import com.bizflow.paymentparty.PaymentPartyRepository;
import com.bizflow.vendor.VendorRepository;

@Service
@Transactional(readOnly = true)
public class CashbookPartyService {

	private final CustomerRepository customerRepository;
	private final VendorRepository vendorRepository;
	private final PaymentPartyRepository paymentPartyRepository;

	public CashbookPartyService(CustomerRepository customerRepository, VendorRepository vendorRepository,
			PaymentPartyRepository paymentPartyRepository) {
		this.customerRepository = customerRepository;
		this.vendorRepository = vendorRepository;
		this.paymentPartyRepository = paymentPartyRepository;
	}

	public List<CashbookParty> list() {
		List<CashbookParty> parties = new ArrayList<>();
		customerRepository.findAll().forEach(customer -> parties
				.add(new CashbookParty(customer.getCustomerId(), customer.getName(), "customer", "Customer")));
		vendorRepository.findAll()
				.forEach(vendor -> parties.add(new CashbookParty(vendor.getVendorId(), vendor.getName(), "vendor", "Vendor")));
		paymentPartyRepository.findAllByOrderByPartyNameAsc().forEach(party -> parties
				.add(new CashbookParty(party.getPartyId(), party.getPartyName(), "paymentParty", party.getPartyType())));
		parties.sort(Comparator.comparing(CashbookParty::name, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(CashbookParty::source)
				.thenComparing(CashbookParty::id));
		return parties;
	}

}
