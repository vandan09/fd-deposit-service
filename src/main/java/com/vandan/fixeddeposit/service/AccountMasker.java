package com.vandan.fixeddeposit.service;

public final class AccountMasker {

    private static final int VISIBLE_DIGITS = 4;

    private AccountMasker() {
    }

    /** "501234567890" -> "XXXXXXXX7890" */
    public static String mask(String accountNumber) {
        if (accountNumber == null) {
            return null;
        }
        if (accountNumber.length() <= VISIBLE_DIGITS) {
            return "X".repeat(accountNumber.length());
        }
        int hidden = accountNumber.length() - VISIBLE_DIGITS;
        return "X".repeat(hidden) + accountNumber.substring(hidden);
    }
}
