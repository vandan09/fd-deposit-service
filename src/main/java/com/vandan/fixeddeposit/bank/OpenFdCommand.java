package com.vandan.fixeddeposit.bank;

public record OpenFdCommand(
        String transactionRef,
        String customerRef,
        String sourceAccount,
        long amount,
        int tenureMonths) {

    // Records print every field by default; keep the account number out of it.
    @Override
    public String toString() {
        return "OpenFdCommand[transactionRef=" + transactionRef + "]";
    }
}
