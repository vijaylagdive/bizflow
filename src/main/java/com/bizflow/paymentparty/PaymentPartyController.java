package com.bizflow.paymentparty;

import java.net.URI;
import java.util.List;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/payment-parties")
public class PaymentPartyController {

	static final List<String> PARTY_TYPES = List.of("Customer", "Vendor", "Landlord", "Employee", "Other");

	private static final Set<String> PARTY_TYPE_LOOKUP = Set.copyOf(PARTY_TYPES);

	private final PaymentPartyRepository paymentPartyRepository;

	public PaymentPartyController(PaymentPartyRepository paymentPartyRepository) {
		this.paymentPartyRepository = paymentPartyRepository;
	}

	@GetMapping
	public List<PaymentParty> list() {
		return paymentPartyRepository.findAllByOrderByPartyNameAsc();
	}

	@GetMapping("/{partyId}")
	public PaymentParty get(@PathVariable Long partyId) {
		return find(partyId);
	}

	@PostMapping
	public ResponseEntity<PaymentParty> create(@Valid @RequestBody PaymentPartyRequest request) {
		PaymentParty party = new PaymentParty();
		apply(party, request);
		PaymentParty saved = paymentPartyRepository.save(party);
		return ResponseEntity.created(URI.create("/payment-parties/" + saved.getPartyId())).body(saved);
	}

	@PutMapping("/{partyId}")
	public PaymentParty update(@PathVariable Long partyId, @Valid @RequestBody PaymentPartyRequest request) {
		PaymentParty party = find(partyId);
		apply(party, request);
		return paymentPartyRepository.save(party);
	}

	@DeleteMapping("/{partyId}")
	public ResponseEntity<Void> delete(@PathVariable Long partyId) {
		if (!paymentPartyRepository.existsById(partyId)) {
			throw new ResponseStatusException(NOT_FOUND, "Payment party not found");
		}
		paymentPartyRepository.deleteById(partyId);
		return ResponseEntity.noContent().build();
	}

	private PaymentParty find(Long partyId) {
		return paymentPartyRepository.findById(partyId)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Payment party not found"));
	}

	private static void apply(PaymentParty party, PaymentPartyRequest request) {
		String partyType = normalizeType(request.getPartyType());
		if (partyType == null) {
			throw new ResponseStatusException(BAD_REQUEST, "partyType must be Customer, Vendor, Landlord, Employee, or Other");
		}
		party.setPartyName(request.getPartyName().trim());
		party.setAddress(blankToNull(request.getAddress()));
		party.setContactNo(blankToNull(request.getContactNo()));
		party.setStateCode(blankToNull(request.getStateCode()));
		party.setPartyType(partyType);
	}

	private static String normalizeType(String partyType) {
		if (partyType == null) {
			return null;
		}
		String trimmed = partyType.trim();
		for (String allowed : PARTY_TYPE_LOOKUP) {
			if (allowed.equalsIgnoreCase(trimmed)) {
				return allowed;
			}
		}
		return null;
	}

	private static String blankToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
