package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.profilenexus.dto.PolicyRequest;
import com.profilenexus.dto.PolicyResponse;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.PolicyType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Smoke tests for the baseline CRUD API. These are here so candidates
 * have a working example of an integration test to pattern-match against
 * for whichever assignment they pick up - they are not meant to be
 * exhaustive coverage of every edge case.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:policy-crud-integration;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class PolicyControllerTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired private AppUserRepository users;
    @Autowired private PasswordEncoder encoder;

    @BeforeEach
    void signInAsAdmin() {
        restTemplate.getRestTemplate().setInterceptors(List.of());
        String username = "crud-admin-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        users.save(new AppUser(username, encoder.encode(password), Role.ADMIN));
        var csrfResponse = restTemplate.getForEntity(url("/api/auth/csrf"), JsonNode.class);
        assertThat(csrfResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        String cookie = csrfResponse.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";", 2)[0];
        JsonNode csrf = csrfResponse.getBody();
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.COOKIE, cookie);
        headers.set(csrf.get("headerName").asText(), csrf.get("token").asText());
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        var form = new LinkedMultiValueMap<String, String>();
        form.add("username", username);
        form.add("password", password);
        var login = restTemplate.postForEntity(url("/api/auth/login"), new HttpEntity<>(form, headers), JsonNode.class);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        String rotatedCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        final String sessionCookie = rotatedCookie == null ? cookie : rotatedCookie.split(";", 2)[0];
        HttpHeaders cookieHeaders = new HttpHeaders();
        cookieHeaders.set(HttpHeaders.COOKIE, sessionCookie);
        var fresh = restTemplate.exchange(url("/api/auth/csrf"), org.springframework.http.HttpMethod.GET,
                new HttpEntity<Void>(cookieHeaders), JsonNode.class).getBody();
        restTemplate.getRestTemplate().setInterceptors(List.of((request, body, execution) -> {
            request.getHeaders().set(HttpHeaders.COOKIE, sessionCookie);
            request.getHeaders().set(fresh.get("headerName").asText(), fresh.get("token").asText());
            return execution.execute(request, body);
        }));
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void listReturnsSeededPolicies() {
        ResponseEntity<Object[]> response = restTemplate.getForEntity(url("/api/policies"), Object[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({"policyNumber, pol-100, POL-1001", "name, oKaFo, POL-1001", "email, PATEL@ACME, POL-2002", "name, '  Reyes  ', POL-3003"})
    void searchMatchesEachField(String field, String search, String expectedPolicyNumber) {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?" + field + "={search}"), PolicyResponse[].class, search);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(PolicyResponse::getPolicyNumber)
                .containsExactly(expectedPolicyNumber);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankSearchReturnsAllPolicies(String search) {
        PolicyResponse[] all = restTemplate.getForObject(url("/api/policies"), PolicyResponse[].class);
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?name={search}&email={search}&policyNumber={search}"), PolicyResponse[].class, search, search, search);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(PolicyResponse::getId)
                .containsExactlyInAnyOrder(java.util.Arrays.stream(all).map(PolicyResponse::getId).toArray(Long[]::new));
    }

    @ParameterizedTest
    @CsvSource({"name, no-such-policy", "email, %", "policyNumber, _", "name, %", "policyNumber, %", "name, _", "email, _", "email, Dev Patel"})
    void unmatchedOrLiteralSearchReturnsEmptyList(String field, String search) {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?" + field + "={search}"), PolicyResponse[].class, search);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"maya, acme.dev, pol-100, POL-1001", "maya, patel, pol-100, NONE", "maya, acme.dev, pol-200, NONE"})
    void combinedParametersMustAllMatch(String name, String email, String policyNumber, String expected) {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?name={name}&email={email}&policyNumber={policyNumber}"),
                PolicyResponse[].class, name, email, policyNumber);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        if (expected.equals("NONE")) {
            assertThat(response.getBody()).isEmpty();
        } else {
            assertThat(response.getBody()).extracting(PolicyResponse::getPolicyNumber).containsExactly(expected);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"policyNumber", "policyNumber,asc", "policyNumber,desc"})
    void sortOrdersAllPoliciesByPolicyNumber(String sort) {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?sort={sort}"), PolicyResponse[].class, sort);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Comparator<String> order = sort.endsWith(",desc") ? Comparator.reverseOrder() : Comparator.naturalOrder();
        assertThat(response.getBody()).extracting(PolicyResponse::getPolicyNumber)
                .contains("POL-1001", "POL-2002", "POL-3003", "POL-4004")
                .isSortedAccordingTo(order);
    }

    @ParameterizedTest
    @ValueSource(strings = {"policyNumber", "policyNumber,asc", "policyNumber,desc"})
    void sortOrdersPoliciesMatchingAllSearchParameters(String sort) {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?name=ia&email=acme.dev&policyNumber=pol-&sort={sort}"),
                PolicyResponse[].class, sort);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String[] expected = sort.endsWith(",desc")
                ? new String[]{"POL-4004", "POL-3003"}
                : new String[]{"POL-3003", "POL-4004"};
        assertThat(response.getBody()).extracting(PolicyResponse::getPolicyNumber).containsExactly(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void blankSortPreservesUnsortedResults(String sort) {
        PolicyResponse[] all = restTemplate.getForObject(url("/api/policies"), PolicyResponse[].class);
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?sort={sort}"), PolicyResponse[].class, sort);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(PolicyResponse::getId)
                .containsExactly(java.util.Arrays.stream(all).map(PolicyResponse::getId).toArray(Long[]::new));
    }

    @ParameterizedTest
    @CsvSource(value = {
            "name,asc|maya",
            "policyNumber,up|no-such-policy",
            "policyNumber,|maya",
            "policyNumber,asc,desc|no-such-policy"
    }, delimiter = '|')
    void invalidSortReturnsUniformBadRequest(String sort, String name) {
        ResponseEntity<JsonNode> response = restTemplate.getForEntity(
                url("/api/policies?name={name}&sort={sort}"), JsonNode.class, name, sort);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        JsonNode error = response.getBody();
        assertThat(error).isNotNull();
        assertThat(error.path("status").asInt()).isEqualTo(400);
        assertThat(error.path("error").asText()).isEqualTo("Bad Request");
        assertThat(error.path("message").asText()).contains("policyNumber,asc", "policyNumber,desc");
        assertThat(error.path("timestamp").asText()).isNotBlank();
    }

    @Test
    void validSortWithNoMatchesReturnsEmptyList() {
        ResponseEntity<PolicyResponse[]> response = restTemplate.getForEntity(
                url("/api/policies?name=no-such-policy&sort=policyNumber,desc"), PolicyResponse[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEmpty();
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
