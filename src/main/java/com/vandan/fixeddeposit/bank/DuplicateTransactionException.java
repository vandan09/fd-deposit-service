package com.vandan.fixeddeposit.bank;

/** Bank returned 409: it has already processed this transactionRef. */
public class DuplicateTransactionException extends RuntimeException {

    public DuplicateTransactionException(String transactionRef) {
        super("Bank already processed " + transactionRef);
    }
}
