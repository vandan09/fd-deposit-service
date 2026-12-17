package com.vandan.fixeddeposit.service;

public class DepositNotFoundException extends RuntimeException {

    public DepositNotFoundException(String transactionRef) {
        super("No deposit found for " + transactionRef);
    }
}
