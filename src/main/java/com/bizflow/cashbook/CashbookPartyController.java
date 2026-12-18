package com.bizflow.cashbook;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cashbook-parties")
public class CashbookPartyController {

	private final CashbookPartyService cashbookPartyService;

	public CashbookPartyController(CashbookPartyService cashbookPartyService) {
		this.cashbookPartyService = cashbookPartyService;
	}

	@GetMapping
	public List<CashbookParty> list() {
		return cashbookPartyService.list();
	}

}
