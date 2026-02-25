package com.example.internaltransfers.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "transfers.idempotency.required=true")
@AutoConfigureMockMvc
class IdempotencyKeyRequirementTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void missingIdempotencyKeyReturns400WhenRequired() throws Exception {
        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account_id\":94001,\"initial_balance\":\"10.00000\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account_id\":94002,\"initial_balance\":\"0.00000\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/transactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source_account_id\":94001,\"destination_account_id\":94002,\"amount\":\"1.00000\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void idempotencyKeyAllowsTransferWhenRequired() throws Exception {
        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account_id\":94003,\"initial_balance\":\"10.00000\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"account_id\":94004,\"initial_balance\":\"0.00000\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/transactions")
                        .header("Idempotency-Key", "required-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"source_account_id\":94003,\"destination_account_id\":94004,\"amount\":\"1.00000\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/accounts/94003"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("9.00000"));

        mockMvc.perform(get("/accounts/94004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("1.00000"));
    }
}

