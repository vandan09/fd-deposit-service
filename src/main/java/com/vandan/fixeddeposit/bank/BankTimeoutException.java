package com.vandan.fixeddeposit.bank;

/** No answer within the read timeout. The bank may still have done the work. */
public class BankTimeoutException extends BankUnavailableException {

    public BankTimeoutException(Throwable cause) {
        super("Bank did not answer in time", cause);
    }
}
