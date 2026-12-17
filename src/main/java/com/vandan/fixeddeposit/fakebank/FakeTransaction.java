package com.vandan.fixeddeposit.fakebank;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FakeTransaction(String transactionRef, String status, String fdAccountNumber, String reason) {

    static FakeTransaction success(String transactionRef, String fdAccountNumber) {
        return new FakeTransaction(transactionRef, "SUCCESS", fdAccountNumber, null);
    }

    static FakeTransaction failed(String transactionRef, String reason) {
        return new FakeTransaction(transactionRef, "FAILED", null, reason);
    }
}
