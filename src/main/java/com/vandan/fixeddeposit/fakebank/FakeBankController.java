package com.vandan.fixeddeposit.fakebank;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stand-in for the real bank. Everything is kept in memory.
 *
 * Special amounts: 13 = insufficient funds, 500 = bank down, 999 = slow (records first, answers after 5s).
 */
@RestController
@RequestMapping("/fake-bank")
public class FakeBankController {

    static final long INSUFFICIENT_FUNDS_AMOUNT = 13;
    static final long BANK_DOWN_AMOUNT = 500;
    static final long SLOW_AMOUNT = 999;
    private static final long SLOW_DELAY_MS = 5_000;

    private final Map<String, FakeTransaction> transactions = new ConcurrentHashMap<>();
    private final AtomicLong fdSequence = new AtomicLong(9_000_001_233L);
    private final AtomicInteger createCalls = new AtomicInteger();
    private final AtomicInteger statusCalls = new AtomicInteger();

    @PostMapping("/fd")
    public ResponseEntity<?> createFd(@RequestBody FakeFdRequest request) throws InterruptedException {
        createCalls.incrementAndGet();

        if (request.amount() == BANK_DOWN_AMOUNT) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        AtomicBoolean isNew = new AtomicBoolean(false);
        FakeTransaction transaction = transactions.computeIfAbsent(request.transactionRef(), ref -> {
            isNew.set(true);
            return request.amount() == INSUFFICIENT_FUNDS_AMOUNT
                    ? FakeTransaction.failed(ref, "INSUFFICIENT_FUNDS")
                    : FakeTransaction.success(ref, "FD" + fdSequence.incrementAndGet());
        });

        if (!isNew.get()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("code", "DUPLICATE_TRANSACTION"));
        }

        if (request.amount() == SLOW_AMOUNT) {
            Thread.sleep(SLOW_DELAY_MS);
        }
        return ResponseEntity.ok(transaction);
    }

    @GetMapping("/transactions/{transactionRef}")
    public ResponseEntity<?> getTransaction(@PathVariable String transactionRef) {
        statusCalls.incrementAndGet();

        FakeTransaction transaction = transactions.get(transactionRef);
        if (transaction == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("code", "NOT_FOUND"));
        }
        return ResponseEntity.ok(transaction);
    }

    // Used by tests to check how many times the bank was actually hit.

    public int createCalls() {
        return createCalls.get();
    }

    public int statusCalls() {
        return statusCalls.get();
    }

    public void reset() {
        transactions.clear();
        createCalls.set(0);
        statusCalls.set(0);
    }
}
