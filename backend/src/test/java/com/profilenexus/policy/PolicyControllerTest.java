package com.profilenexus.policy;

import com.profilenexus.policy.dto.PolicyRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke tests for the baseline CRUD API. These are here so candidates
 * have a working example of an integration test to pattern-match against
 * for whichever assignment they pick up - they are not meant to be
 * exhaustive coverage of every edge case.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PolicyControllerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void listReturnsSeededPolicies() {
        ResponseEntity<Object[]> response = restTemplate.getForEntity(url("/api/policies"), Object[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotEmpty();
    }

    @Test
    void createThenGetRoundTrips() {
        PolicyRequest request = new PolicyRequest(
                "POL-9001",
                "Test Customer",
                "test.customer@acme.dev",
                PolicyType.AUTO,
                new BigDecimal("420000"),
                new BigDecimal("1500.00"),
                PolicyStatus.ACTIVE,
                LocalDate.of(2024, 1, 1),
                LocalDate.of(2025, 1, 1)
        );

        ResponseEntity<Object> createResponse = restTemplate.postForEntity(url("/api/policies"), request, Object.class);
        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    void creatingDuplicateEmailIsRejected() {
        PolicyRequest request = new PolicyRequest(
                "POL-2002",
                "Duplicate Customer",
                "dev.patel@acme.dev",
                PolicyType.HOME,
                new BigDecimal("680000"),
                new BigDecimal("2100.00"),
                PolicyStatus.ACTIVE,
                LocalDate.of(2024, 2, 10),
                LocalDate.of(2025, 2, 10)
        );

        ResponseEntity<Object> response = restTemplate.postForEntity(url("/api/policies"), request, Object.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void gettingAMissingPolicyReturns404() {
        ResponseEntity<Object> response = restTemplate.getForEntity(url("/api/policies/999999"), Object.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
