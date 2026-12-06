package com.example.payment.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentControllerTest {

    @Autowired
    private MockMvc mvc;

    private String createPayment(String json) throws Exception {
        String body = mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void fullPaymentLifecycle() throws Exception {
        String id = createPayment("""
                {"amount": 50.00, "currency": "EUR", "customerId": "cus_api",
                 "paymentMethod": "card_mc", "capture": false}""");

        mvc.perform(get("/api/payments/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHORIZED"));
        mvc.perform(post("/api/payments/" + id + "/capture"))
                .andExpect(jsonPath("$.status").value("CAPTURED"));
        mvc.perform(post("/api/payments/" + id + "/refunds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 20, \"reason\": \"damaged\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(20));
        mvc.perform(get("/api/payments/" + id))
                .andExpect(jsonPath("$.status").value("PARTIALLY_REFUNDED"))
                .andExpect(jsonPath("$.refundableAmount").value(30.00));
        mvc.perform(get("/api/payments").param("customerId", "cus_api"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void idempotencyKeyReturnsSamePayment() throws Exception {
        String json = """
                {"amount": 5, "currency": "USD", "customerId": "c", "paymentMethod": "card"}""";
        String first = mvc.perform(post("/api/payments").header("Idempotency-Key", "idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/payments").header("Idempotency-Key", "idem-1")
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(jsonPath("$.id").value(JsonPath.<String>read(first, "$.id")));
    }

    @Test
    void validationErrors() throws Exception {
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": -1, \"currency\": \"USD\", \"customerId\": \"c\", \"paymentMethod\": \"m\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("amount must be greater than 0"));
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 1, \"currency\": \"USD\", \"customerId\": \"c\", \"paymentMethod\": \"m\", \"capture\": \"false\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("malformed request body"));
    }

    @Test
    void refundRequiresAmount() throws Exception {
        String id = createPayment("""
                {"amount": 10, "currency": "USD", "customerId": "c", "paymentMethod": "card"}""");
        mvc.perform(post("/api/payments/" + id + "/refunds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": null}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/payments/" + id)).andExpect(jsonPath("$.status").value("CAPTURED"));
    }

    @Test
    void unknownPaymentReturns404() throws Exception {
        mvc.perform(get("/api/payments/pay_nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("payment not found: pay_nope"));
    }
}
