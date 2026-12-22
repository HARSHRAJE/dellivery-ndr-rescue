package com.dellivery.ndrrescue;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
		"ingestion.api-token=ingestion-test-token",
		"ndr.read-api-token=read-test-token"
})
@AutoConfigureMockMvc
class NdrRescueApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void ndrListRequiresItsSeparateReadOnlyToken() throws Exception {
		mockMvc.perform(get("/api/ndr"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer ingestion-test-token"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer read-test-token")
						.param("page", "0")
						.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isArray())
				.andExpect(jsonPath("$.size").value(1));
	}

	@Test
	void retrievalRoutesValidatePaginationAndReturnNotFound() throws Exception {
		mockMvc.perform(get("/api/ndr")
						.header("Authorization", "Bearer read-test-token")
						.param("page", "-1"))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/api/ndr/absent")
						.header("Authorization", "Bearer read-test-token"))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/shipments/absent")
						.header("Authorization", "Bearer read-test-token"))
				.andExpect(status().isNotFound());
	}
}
