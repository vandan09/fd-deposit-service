package com.vandan.fixeddeposit.bank;

public record BankTransaction(String transactionRef, String status, String fdAccountNumber, String reason) {
}
