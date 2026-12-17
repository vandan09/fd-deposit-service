package com.vandan.fixeddeposit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;

/**
 * One test per row of the scenario table in the assignment.
 */
@ExtendWith(OutputCaptureExtension.class)
class DepositScenariosTest extends IntegrationTestBase {

    private static final String CLIENT_ID = "novio";
    private static final String ACCOUNT = "501234567890";

    @Test
    @DisplayName("1. Valid request opens the FD")
    void validRequestOpensFd() {
        ResponseEntity<JsonNode> response = createDeposit(newKey(), body(25000));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode json = response.getBody();
        assertThat(json.get("status").asText()).isEqualTo("SUCCESS");
        assertThat(json.get("transactionRef").asText()).startsWith("FD").hasSize(20);
        assertThat(json.get("fdAccountNumber").asText()).startsWith("FD");
        assertThat(json.get("reasonCode").isNull()).isTrue();
        assertThat(json.get("maskedSourceAccount").asText()).isEqualTo("XXXXXXXX7890");
    }

    @Test
    @DisplayName("2. Same request with the same key returns the same result without a second create")
    void sameKeyReturnsSameResult() {
        String key = newKey();
        JsonNode first = createDeposit(key, body(25000)).getBody();

        ResponseEntity<JsonNode> second = createDeposit(key, body(25000));

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(second.getBody()).isEqualTo(first);
        assertThat(fakeBank.createCalls()).isEqualTo(1);
    }

    @Test
    @DisplayName("3. Amount 13 fails with INSUFFICIENT_FUNDS, and a retry gives the same answer")
    void insufficientFunds() {
        String key = newKey();

        ResponseEntity<JsonNode> first = createDeposit(key, body(13));
        ResponseEntity<JsonNode> retry = createDeposit(key, body(13));

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody().get("status").asText()).isEqualTo("FAILED");
        assertThat(first.getBody().get("reasonCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getBody()).isEqualTo(first.getBody());
        assertThat(fakeBank.createCalls()).isEqualTo(1);
    }

    @Test
    @DisplayName("4. Slow bank (amount 999) gives 202 PENDING with the transactionRef")
    void slowBankGivesPending() {
        ResponseEntity<JsonNode> response = createDeposit(newKey(), body(999));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody().get("status").asText()).isEqualTo("PENDING");
        assertThat(response.getBody().get("transactionRef").asText()).startsWith("FD").hasSize(20);
        assertThat(response.getBody().get("fdAccountNumber").isNull()).isTrue();
    }

    @Test
    @DisplayName("5. Retrying the slow request finds the FD through the status API, no second FD")
    void retryAfterTimeoutFindsTheFd() {
        String key = newKey();
        ResponseEntity<JsonNode> pending = createDeposit(key, body(999));
        assertThat(pending.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        ResponseEntity<JsonNode> retry = createDeposit(key, body(999));

        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getBody().get("status").asText()).isEqualTo("SUCCESS");
        assertThat(retry.getBody().get("transactionRef").asText())
                .isEqualTo(pending.getBody().get("transactionRef").asText());
        assertThat(retry.getBody().get("fdAccountNumber").asText()).startsWith("FD");
        assertThat(fakeBank.createCalls()).isEqualTo(1);
    }

    @Test
    @DisplayName("6. Bank down (amount 500) gives 503 BANK_UNAVAILABLE, SOFT")
    void bankDown() {
        ResponseEntity<JsonNode> response = createDeposit(newKey(), body(500));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody().get("reasonCode").asText()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(response.getBody().get("rejectType").asText()).isEqualTo("SOFT");
        assertThat(response.getBody().get("transactionRef").asText()).startsWith("FD");
    }

    @Test
    @DisplayName("7. After 5 bank failures in a row, the next request gets 503 without touching the bank")
    void circuitBreakerOpensAfterFiveFailures() {
        for (int i = 0; i < 5; i++) {
            assertThat(createDeposit(newKey(), body(500)).getStatusCode())
                    .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }
        assertThat(circuitBreakers.circuitBreaker("bank").getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int createCallsBefore = fakeBank.createCalls();
        int statusCallsBefore = fakeBank.statusCalls();

        ResponseEntity<JsonNode> next = createDeposit(newKey(), body(25000));

        assertThat(next.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(next.getBody().get("reasonCode").asText()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(next.getBody().get("rejectType").asText()).isEqualTo("SOFT");
        assertThat(fakeBank.createCalls()).isEqualTo(createCallsBefore);
        assertThat(fakeBank.statusCalls()).isEqualTo(statusCallsBefore);
    }

    @Test
    @DisplayName("8. Invalid input gives 400 with field errors, HARD")
    void invalidInput() {
        Map<String, Object> body = body(25000);
        body.put("tenureMonths", 3);

        ResponseEntity<JsonNode> response = createDeposit(newKey(), body);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("reasonCode").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.getBody().get("rejectType").asText()).isEqualTo("HARD");
        JsonNode errors = response.getBody().get("errors");
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).get("field").asText()).isEqualTo("tenureMonths");
        assertThat(fakeBank.createCalls()).isZero();
    }

    @Test
    @DisplayName("8b. Every invalid field is reported, one error each")
    void allInvalidFieldsReported() {
        Map<String, Object> body = new HashMap<>();
        body.put("customerRef", "");
        body.put("sourceAccount", "12AB");
        body.put("amount", 9.5);
        body.put("tenureMonths", 61);

        ResponseEntity<JsonNode> response = createDeposit(newKey(), body);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("errors").findValuesAsText("field"))
                .containsExactly("customerRef", "sourceAccount", "amount", "tenureMonths");
    }

    @Test
    @DisplayName("9. Missing Idempotency-Key gives 400")
    void missingIdempotencyKey() {
        ResponseEntity<JsonNode> response = createDeposit(null, body(25000));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("rejectType").asText()).isEqualTo("HARD");
        assertThat(response.getBody().get("errors").findValuesAsText("field")).containsExactly("Idempotency-Key");
        assertThat(response.getBody().get("transactionRef").isNull()).isTrue();
        assertThat(fakeBank.createCalls()).isZero();
    }

    @Test
    @DisplayName("10. GET for an unknown reference gives 404")
    void unknownReference() {
        ResponseEntity<JsonNode> response = http.getForEntity("/v1/deposits/FD000000000000000000", JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().get("reasonCode").asText()).isEqualTo("NOT_FOUND");
        assertThat(response.getBody().get("transactionRef").asText()).isEqualTo("FD000000000000000000");
    }

    @Test
    @DisplayName("10b. GET for a known reference returns the bank's result")
    void knownReference() {
        String ref = createDeposit(newKey(), body(25000)).getBody().get("transactionRef").asText();

        ResponseEntity<JsonNode> response = http.getForEntity("/v1/deposits/" + ref, JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("status").asText()).isEqualTo("SUCCESS");
        assertThat(response.getBody().get("transactionRef").asText()).isEqualTo(ref);
    }

    @Test
    @DisplayName("11. Logs never contain the full account number")
    void logsHideAccountNumber(CapturedOutput output) {
        createDeposit(newKey(), body(25000));
        createDeposit(newKey(), body(13));
        createDeposit(newKey(), body(500));
        Map<String, Object> invalid = body(25000);
        invalid.put("tenureMonths", 3);
        createDeposit(newKey(), invalid);

        assertThat(output).contains("transactionRef=FD", "outcome=SUCCESS", "outcome=FAILED",
                "outcome=BANK_UNAVAILABLE", "outcome=VALIDATION_FAILED", "tookMs=");
        assertThat(output).doesNotContain(ACCOUNT);
    }

    private ResponseEntity<JsonNode> createDeposit(String idempotencyKey, Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Client-Id", CLIENT_ID);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return http.exchange("/v1/deposits", HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    private static Map<String, Object> body(long amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("customerRef", "CUST-1001");
        body.put("sourceAccount", ACCOUNT);
        body.put("amount", amount);
        body.put("tenureMonths", 12);
        return body;
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }
}
