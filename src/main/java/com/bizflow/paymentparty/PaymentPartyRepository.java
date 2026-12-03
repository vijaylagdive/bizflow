package com.bizflow.paymentparty;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentPartyRepository extends JpaRepository<PaymentParty, Long> {

	List<PaymentParty> findAllByOrderByPartyNameAsc();

}
