package com.vandan.fixeddeposit.bank;

/** Could not connect to the bank at all. */
public class BankUnreachableException extends BankUnavailableException {

    public BankUnreachableException(Throwable cause) {
        super("Could not connect to the bank", cause);
    }
}
