package com.vandan.fixeddeposit.bank;

/**
 * Bank's status API returned 404. Only used inside the connector so the circuit breaker
 * can ignore it; callers get an empty Optional instead.
 */
public class TransactionNotFoundException extends RuntimeException {

    public TransactionNotFoundException(String transactionRef) {
        super("Bank has no transaction " + transactionRef, null, false, false);
    }
}
