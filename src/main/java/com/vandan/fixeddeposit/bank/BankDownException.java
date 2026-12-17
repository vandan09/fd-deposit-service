package com.vandan.fixeddeposit.bank;

/** Bank answered 503 (or another 5xx). */
public class BankDownException extends BankUnavailableException {

    public BankDownException(int status) {
        super("Bank responded with HTTP " + status);
    }
}
