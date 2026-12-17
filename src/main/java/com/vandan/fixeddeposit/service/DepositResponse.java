package com.vandan.fixeddeposit.service;

public record DepositResponse(
        String transactionRef,
        DepositStatus status,
        String fdAccountNumber,
        String reasonCode,
        String maskedSourceAccount) {

    static DepositResponse pending(String transactionRef, String maskedSourceAccount) {
        return new DepositResponse(transactionRef, DepositStatus.PENDING, null, null, maskedSourceAccount);
    }
}
