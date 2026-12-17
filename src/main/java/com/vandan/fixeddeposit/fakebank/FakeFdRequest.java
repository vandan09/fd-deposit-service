package com.vandan.fixeddeposit.fakebank;

public record FakeFdRequest(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        long amount,
        int tenureMonths) {
}
