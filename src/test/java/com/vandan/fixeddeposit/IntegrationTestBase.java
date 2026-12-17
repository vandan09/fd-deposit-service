package com.vandan.fixeddeposit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.vandan.fixeddeposit.fakebank.FakeBankController;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

/**
 * Starts the real app on a free port. The service calls the fake bank over real HTTP,
 * so the bank URL has to know the port before the context starts (RANDOM_PORT wouldn't).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
public abstract class IntegrationTestBase {

    private static final int PORT = freePort();

    @DynamicPropertySource
    static void serverPort(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
    }

    @Autowired
    protected TestRestTemplate http;

    @Autowired
    protected FakeBankController fakeBank;

    @Autowired
    protected CircuitBreakerRegistry circuitBreakers;

    @BeforeEach
    protected void cleanSlate() {
        fakeBank.reset();
        circuitBreakers.circuitBreaker("bank").reset();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
