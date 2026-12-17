package com.vandan.fixeddeposit.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.vandan.fixeddeposit.api.DepositRequest;
import com.vandan.fixeddeposit.bank.BankConnector;
import com.vandan.fixeddeposit.bank.BankTimeoutException;
import com.vandan.fixeddeposit.bank.BankTransaction;
import com.vandan.fixeddeposit.bank.BankUnavailableException;
import com.vandan.fixeddeposit.bank.DuplicateTransactionException;
import com.vandan.fixeddeposit.bank.OpenFdCommand;

@Service
public class DepositService {

    private final BankConnector bank;

    public DepositService(BankConnector bank) {
        this.bank = bank;
    }

    /**
     * Always asks the bank first. If it already knows this transactionRef (a retry, or an earlier
     * call that timed out on our side), we return what it says and never create a second FD.
     */
    public DepositResponse openDeposit(String transactionRef, DepositRequest request) {
        String maskedAccount = AccountMasker.mask(request.sourceAccount());

        Optional<BankTransaction> existing = bank.findTransaction(transactionRef);
        if (existing.isPresent()) {
            return toResponse(existing.get(), maskedAccount);
        }

        OpenFdCommand command = new OpenFdCommand(
                transactionRef,
                request.customerRef(),
                request.sourceAccount(),
                request.amount().longValueExact(),
                request.tenureMonths());

        try {
            return toResponse(bank.openFd(command), maskedAccount);
        } catch (BankTimeoutException e) {
            // The bank may have opened the FD anyway. Don't guess, let the caller check back.
            return DepositResponse.pending(transactionRef, maskedAccount);
        } catch (DuplicateTransactionException e) {
            // Another request with the same key got there first. The bank has the answer.
            return bank.findTransaction(transactionRef)
                    .map(transaction -> toResponse(transaction, maskedAccount))
                    .orElseThrow(() -> new BankUnavailableException(
                            "Bank reported a duplicate but has no record of " + transactionRef));
        }
    }

    public DepositResponse getDeposit(String transactionRef) {
        // The bank's status response doesn't include the source account, so there's nothing to mask here.
        return bank.findTransaction(transactionRef)
                .map(transaction -> toResponse(transaction, null))
                .orElseThrow(() -> new DepositNotFoundException(transactionRef));
    }

    private static DepositResponse toResponse(BankTransaction transaction, String maskedAccount) {
        return new DepositResponse(
                transaction.transactionRef(),
                DepositStatus.valueOf(transaction.status()),
                transaction.fdAccountNumber(),
                transaction.reason(),
                maskedAccount);
    }
}
