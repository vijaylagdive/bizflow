package com.bizflow.paymentparty;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
@Transactional
class PaymentPartyControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void createsReadsUpdatesAndDeletesAParty() throws Exception {
		String location = mockMvc.perform(post("/payment-parties")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "partyName": "Meera Traders",
								  "address": "12 Market Road, Pune",
								  "contactNo": "9876543210",
								  "stateCode": "27",
								  "partyType": "customer"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.partyName").value("Meera Traders"))
				.andExpect(jsonPath("$.partyType").value("Customer"))
				.andReturn()
				.getResponse()
				.getHeader("Location");
		String partyId = location.substring(location.lastIndexOf('/') + 1);

		mockMvc.perform(get("/payment-parties"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].contactNo").value("9876543210"))
				.andExpect(jsonPath("$[0].stateCode").value("27"));

		mockMvc.perform(put("/payment-parties/" + partyId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "partyName": "Meera Traders Pvt Ltd",
								  "address": "18 Market Road, Pune",
								  "contactNo": "9876500000",
								  "stateCode": "29",
								  "partyType": "Vendor"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.partyName").value("Meera Traders Pvt Ltd"))
				.andExpect(jsonPath("$.partyType").value("Vendor"))
				.andExpect(jsonPath("$.stateCode").value("29"));

		mockMvc.perform(delete("/payment-parties/" + partyId))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/payment-parties/" + partyId))
				.andExpect(status().isNotFound());
	}

	@Test
	void rejectsAnUnknownPartyType() throws Exception {
		mockMvc.perform(post("/payment-parties")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"partyName":"Someone","partyType":"Friend"}
								"""))
				.andExpect(status().isBadRequest());
	}

}
