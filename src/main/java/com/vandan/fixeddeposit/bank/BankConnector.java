package com.vandan.fixeddeposit.bank;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;

/**
 * The only place that talks to the bank. Turns HTTP results into something the service can act on.
 *
 * Both calls share one circuit breaker. Only the status read is retried (once, on a connection
 * failure). Creating an FD moves money, so it is never retried here.
 */
@Component
public class BankConnector {

    private final RestClient bank;
    private final CircuitBreaker circuitBreaker;
    private final Retry statusReadRetry;

    public BankConnector(RestClient bankRestClient, CircuitBreakerRegistry circuitBreakers, RetryRegistry retries) {
        this.bank = bankRestClient;
        this.circuitBreaker = circuitBreakers.circuitBreaker("bank");
        this.statusReadRetry = retries.retry("bankStatusRead");
    }

    public Optional<BankTransaction> findTransaction(String transactionRef) {
        Supplier<BankTransaction> statusCall = () -> call(() -> bank.get()
                .uri("/transactions/{ref}", transactionRef)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), (req, res) -> {
                    throw new TransactionNotFoundException(transactionRef);
                })
                .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                    throw new BankDownException(res.getStatusCode().value());
                })
                .body(BankTransaction.class));

        Supplier<BankTransaction> guarded = Retry.decorateSupplier(statusReadRetry,
                CircuitBreaker.decorateSupplier(circuitBreaker, statusCall));
        try {
            return Optional.of(guarded.get());
        } catch (TransactionNotFoundException notFound) {
            return Optional.empty();
        } catch (CallNotPermittedException open) {
            throw circuitOpen(open);
        }
    }

    public BankTransaction openFd(OpenFdCommand command) {
        Supplier<BankTransaction> createCall = () -> call(() -> bank.post()
                .uri("/fd")
                .contentType(MediaType.APPLICATION_JSON)
                .body(command)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(), (req, res) -> {
                    throw new DuplicateTransactionException(command.transactionRef());
                })
                .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                    throw new BankDownException(res.getStatusCode().value());
                })
                .body(BankTransaction.class));

        try {
            return CircuitBreaker.decorateSupplier(circuitBreaker, createCall).get();
        } catch (CallNotPermittedException open) {
            throw circuitOpen(open);
        }
    }

    private static BankTransaction call(Supplier<BankTransaction> request) {
        try {
            return request.get();
        } catch (ResourceAccessException e) {
            if (isTimeout(e)) {
                throw new BankTimeoutException(e);
            }
            throw new BankUnreachableException(e);
        }
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException || t instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static BankUnavailableException circuitOpen(CallNotPermittedException e) {
        return new BankUnavailableException("Circuit breaker is open, not calling the bank", e);
    }
}
