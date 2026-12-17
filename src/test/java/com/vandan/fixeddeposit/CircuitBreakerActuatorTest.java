package com.vandan.fixeddeposit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Bonus 2: circuit breaker state is visible on /actuator/circuitbreakers.
 */
class CircuitBreakerActuatorTest extends IntegrationTestBase {

    @Test
    void showsClosedStateByDefault() {
        assertThat(bankBreakerState()).isEqualTo("CLOSED");
    }

    @Test
    void showsOpenStateAfterItTrips() {
        circuitBreakers.circuitBreaker("bank").transitionToOpenState();

        assertThat(bankBreakerState()).isEqualTo("OPEN");
    }

    private String bankBreakerState() {
        ResponseEntity<JsonNode> response = http.getForEntity("/actuator/circuitbreakers", JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().path("circuitBreakers").path("bank").path("state").asText();
    }
}
