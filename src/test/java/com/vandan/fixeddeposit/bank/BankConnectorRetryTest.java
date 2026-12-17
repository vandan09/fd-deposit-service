package com.vandan.fixeddeposit.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.vandan.fixeddeposit.IntegrationTestBase;

import io.github.resilience4j.retry.RetryRegistry;

/**
 * Bonus 1: the status read is retried once on a connection failure, the create call never is.
 * Uses the real circuit breaker and retry settings from application.yml, with a mocked bank.
 */
class BankConnectorRetryTest extends IntegrationTestBase {

    private static final String BANK = "http://bank.test";
    private static final String REF = "FD0123456789abcdef01";

    @Autowired
    private RetryRegistry retries;

    private MockRestServiceServer mockBank;
    private BankConnector connector;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BANK);
        mockBank = MockRestServiceServer.bindTo(builder).build();
        connector = new BankConnector(builder.build(), circuitBreakers, retries);
    }

    @Test
    void statusReadIsRetriedOnceAfterConnectionFailure() {
        mockBank.expect(once(), requestTo(BANK + "/transactions/" + REF))
                .andRespond(withException(new ConnectException("Connection refused")));
        mockBank.expect(once(), requestTo(BANK + "/transactions/" + REF))
                .andRespond(withSuccess("""
                        {"transactionRef":"%s","status":"SUCCESS","fdAccountNumber":"FD9000001234"}
                        """.formatted(REF), MediaType.APPLICATION_JSON));

        Optional<BankTransaction> transaction = connector.findTransaction(REF);

        assertThat(transaction).isPresent();
        assertThat(transaction.get().fdAccountNumber()).isEqualTo("FD9000001234");
        mockBank.verify();
    }

    @Test
    void statusReadGivesUpAfterTheSecondConnectionFailure() {
        mockBank.expect(once(), requestTo(BANK + "/transactions/" + REF))
                .andRespond(withException(new ConnectException("Connection refused")));
        mockBank.expect(once(), requestTo(BANK + "/transactions/" + REF))
                .andRespond(withException(new ConnectException("Connection refused")));

        assertThatThrownBy(() -> connector.findTransaction(REF)).isInstanceOf(BankUnreachableException.class);
        mockBank.verify();
    }

    @Test
    void createIsNeverRetriedOnConnectionFailure() {
        mockBank.expect(once(), requestTo(BANK + "/fd"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withException(new ConnectException("Connection refused")));

        assertThatThrownBy(() -> connector.openFd(command())).isInstanceOf(BankUnreachableException.class);
        // verify() fails if a second POST was attempted
        mockBank.verify();
    }

    @Test
    void createIsNeverRetriedOnTimeout() {
        mockBank.expect(once(), requestTo(BANK + "/fd"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> connector.openFd(command())).isInstanceOf(BankTimeoutException.class);
        mockBank.verify();
    }

    private static OpenFdCommand command() {
        return new OpenFdCommand(REF, "CUST-1001", "501234567890", 25000, 12);
    }
}
