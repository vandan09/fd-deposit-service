package com.vandan.fixeddeposit.bank;

/**
 * We couldn't get an answer from the bank. Trying again later may work.
 */
public class BankUnavailableException extends RuntimeException {

    public BankUnavailableException(String message) {
        super(message);
    }

    public BankUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
