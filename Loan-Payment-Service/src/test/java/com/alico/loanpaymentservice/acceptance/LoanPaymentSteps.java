package com.alico.loanpaymentservice.acceptance;

import com.alico.loanpaymentservice.dto.LoanPaymentArrangementCreateRequestDto;
import com.alico.loanpaymentservice.dto.SubmitPaymentRequestDto;
import com.alico.loanpaymentservice.entity.LoanPaymentArrangement;
import com.alico.loanpaymentservice.outbox.repo.OutboxEventRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentArrangementRepository;
import com.alico.loanpaymentservice.repository.LoanPaymentTxRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.Before;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

public class LoanPaymentSteps {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoanPaymentArrangementRepository arrangementRepo;

    @Autowired
    private LoanPaymentTxRepository txRepo;

    @Autowired
    private OutboxEventRepository outboxRepo;

    private String roleAuthority;
    private int lastStatus;
    private JsonNode lastJson;
    private String firstTransactionId;
    private LocalDateTime baselineDueDate;

    @Before
    public void cleanDatabase() {
        outboxRepo.deleteAll();
        txRepo.deleteAll();
        arrangementRepo.deleteAll();
        roleAuthority = null;
        lastStatus = 0;
        lastJson = null;
        firstTransactionId = null;
        baselineDueDate = LocalDateTime.now().plusDays(10);
    }

    @Given("an authenticated customer token for arrangement flow")
    public void authenticatedCustomerToken() {
        this.roleAuthority = "ROLE_CUSTOMER";
    }

    @Given("an authenticated admin token")
    public void authenticatedAdminToken() {
        this.roleAuthority = "ROLE_ADMIN";
    }

    @Given("an unauthenticated client")
    public void unauthenticatedClient() {
        this.roleAuthority = null;
    }

    @And("an existing arrangement {string} for loan {string} with totalAmount {bigdecimal} due in {int} days")
    public void existingArrangement(String arrangementUuid, String loanUuid, BigDecimal totalAmount, int days) {
        LoanPaymentArrangement arrangement = new LoanPaymentArrangement();
        arrangement.setArrangementUUID(arrangementUuid);
        arrangement.setLoanAgreementUUID(loanUuid);
        arrangement.setTotalAmount(totalAmount);
        arrangement.setInstallmentSize(4);
        arrangement.setExpectedPaymentDate(baselineDueDate.withNano(0));
        arrangementRepo.save(arrangement);
    }

    @When("the client creates a loan payment arrangement {string} for loan {string} with totalAmount {bigdecimal} in {int} installments due in {int} days")
    public void createArrangement(String arrangementUuid, String loanUuid, BigDecimal totalAmount, int installments, int days) throws Exception {
        LoanPaymentArrangementCreateRequestDto dto = new LoanPaymentArrangementCreateRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setLoanAgreementUUID(loanUuid);
        dto.setTotalAmount(totalAmount);
        dto.setInstallmentSize(installments);
        dto.setExpectedPaymentDate(baselineDueDate.withNano(0));

        executePost("/api/v1/payment/loan/arrangement", dto, null);
    }

    @When("the client submits a payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void submitPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setPayAmount(payAmount);
        dto.setPaymentDate(baselineDueDate.minusDays(5).withNano(0));
        dto.setIdempotencyKey(idempotencyKey);

        executePost("/api/v1/payment/loan/submit-payment", dto, idempotencyKey);
        if (lastStatus == 200 && lastJson != null && lastJson.hasNonNull("transactionId") && firstTransactionId == null) {
            firstTransactionId = lastJson.get("transactionId").asText();
        }
    }

    @When("the client replays the same payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void replayPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        submitPayment(payAmount, arrangementUuid, idempotencyKey);
    }

    @When("the client submits a mismatched payment of {bigdecimal} on arrangement {string} with idempotency key {string}")
    public void mismatchedPayment(BigDecimal payAmount, String arrangementUuid, String idempotencyKey) throws Exception {
        submitPayment(payAmount, arrangementUuid, idempotencyKey);
    }

    @When("the client attempts to submit an unauthenticated payment of {bigdecimal} on arrangement {string}")
    public void unauthenticatedPayment(BigDecimal payAmount, String arrangementUuid) throws Exception {
        SubmitPaymentRequestDto dto = new SubmitPaymentRequestDto();
        dto.setArrangementUUID(arrangementUuid);
        dto.setPayAmount(payAmount);
        dto.setPaymentDate(baselineDueDate.withNano(0));
        executePost("/api/v1/payment/loan/submit-payment", dto, "unauth-key");
    }

    @Then("the HTTP response status is {int}")
    public void assertStatus(int expectedStatus) {
        assertEquals(expectedStatus, lastStatus);
    }

    @And("the applied amount is {bigdecimal}")
    public void assertAppliedAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("appliedAmount").decimalValue().compareTo(expected));
    }

    @And("the unapplied suspense amount is {bigdecimal}")
    public void assertSuspenseAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("unappliedSuspenseAmount").decimalValue().compareTo(expected));
    }

    @And("the remaining amount is {bigdecimal}")
    public void assertRemainingAmount(BigDecimal expected) {
        assertNotNull(lastJson);
        assertEquals(0, lastJson.get("updatedRemainingAmount").decimalValue().compareTo(expected));
    }

    @And("the replayed transaction id matches the first payment")
    public void assertReplayTxMatches() {
        assertNotNull(firstTransactionId);
        assertNotNull(lastJson);
        assertEquals(firstTransactionId, lastJson.get("transactionId").asText());
    }

    @When("the client attempts to create threshold {string} with value {string} for product {string}")
    public void createThreshold(String key, String value, String productCode) throws Exception {
        java.util.Map<String, Object> body = java.util.Map.of(
            "thresholdKey", key,
            "productCode", productCode,
            "thresholdValue", value,
            "description", "BDD threshold check"
        );
        executePost("/api/v1/loan-payment/thresholds", body, null);
    }

    private void executePost(String uri, Object payload, String idempotencyKey) throws Exception {
        MockHttpServletRequestBuilder request = post(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(payload));
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        if (roleAuthority != null) {
            request.with(jwt().authorities(new SimpleGrantedAuthority(roleAuthority)));
        }
        MvcResult result = mockMvc.perform(request).andReturn();
        this.lastStatus = result.getResponse().getStatus();
        String body = result.getResponse().getContentAsString();
        this.lastJson = (body != null && !body.isBlank() && body.trim().startsWith("{"))
            ? objectMapper.readTree(body)
            : null;
    }
}
