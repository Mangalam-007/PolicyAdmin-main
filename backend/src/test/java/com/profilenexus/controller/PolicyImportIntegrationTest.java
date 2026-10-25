package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.dto.PolicyCsvValidationResult;
import com.profilenexus.entity.PolicyImportSession;
import com.profilenexus.repository.PolicyImportRepository;
import com.profilenexus.repository.PolicyRepository;
import com.profilenexus.service.PolicyCsvParser;
import com.profilenexus.service.PolicyImportService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:policy-import-integration;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
// Only dependency injection is needed: no mocks or test-managed transactions.
// Each service transaction must really commit or roll back before assertions run.
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class PolicyImportIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PolicyImportRepository imports;
    @Autowired PolicyRepository policies;
    @Autowired PolicyImportService service;

    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy springSecurityFilterChain;

    @BeforeEach
    void signInAsAdmin() throws Exception {
        // Use real authentication; do not disable filters or transaction boundaries.
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain).build();
        String username = "import-admin-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        users.save(new AppUser(username, encoder.encode(password), Role.ADMIN));
        var csrfResult = mvc.perform(get("/api/auth/csrf")).andReturn();
        var csrf = mapper.readTree(csrfResult.getResponse().getContentAsString());
        var session = (MockHttpSession) csrfResult.getRequest().getSession(false);
        var login = mvc.perform(post("/api/auth/login").session(session)
                        .header(csrf.get("headerName").asText(), csrf.get("token").asText())
                        .param("username", username).param("password", password))
                .andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);
        var tokenResult = mvc.perform(get("/api/auth/csrf").session(session)).andReturn();
        csrf = mapper.readTree(tokenResult.getResponse().getContentAsString());
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(springSecurityFilterChain)
                .defaultRequest(get("/").session(session)
                        .header(csrf.get("headerName").asText(), csrf.get("token").asText())).build();
    }

    private static final String HEADER = String.join(",", PolicyCsvParser.HEADERS) + "\n";

    private String number() {
        return "IT-" + UUID.randomUUID();
    }

    private String row(String number, String email) {
        return number + ",Jane Smith," + email
                + ",AUTO,10000,100,ACTIVE,2026-01-01,2027-01-01\n";
    }

    private JsonNode preview(String csv) throws Exception {
        var file = new MockMultipartFile("file", "policies.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
        String body = mvc.perform(multipart("/api/policies/import/preview").file(file))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }

    private org.springframework.test.web.servlet.ResultActions commit(String id) throws Exception {
        return mvc.perform(post("/api/policies/import/commit").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(java.util.Map.of("importId", id))));
    }

    private PolicyImportSession session(JsonNode preview) {
        return imports.findById(UUID.fromString(preview.get("importId").asText())).orElseThrow();
    }

    @Test
    void previewPersistsExactDataButDoesNotCreatePolicies() throws Exception {
        long before = policies.count();
        String number = number();
        JsonNode response = preview(HEADER + row(number, "jane@example.com"));
        assertThat(response.get("status").asText()).isEqualTo("READY");
        assertThat(response.get("canImport").asBoolean()).isTrue();
        assertThat(response.at("/summary/valid").asInt()).isEqualTo(1);
        var stored = session(response);
        var result = mapper.readValue(stored.getPreviewJson(), PolicyCsvValidationResult.class);
        assertThat(result.rows().getFirst().policy().getPolicyNumber()).isEqualTo(number);
        assertThat(stored.getExpiresAt()).isAfter(stored.getCreatedAt());
        assertThat(policies.count()).isEqualTo(before);
        assertThat(policies.existsByPolicyNumberIgnoreCase(number)).isFalse();
    }

    @Test
    void commitCreatesAllPoliciesAndRetryReturnsSameResultEvenAfterExpiry() throws Exception {
        long before = policies.count();
        String first = number();
        String second = number();
        JsonNode response = preview(HEADER + row(first, "jane@example.com") + row(second, "john@example.com"));
        String id = response.get("importId").asText();
        String committed = commit(id).andExpect(status().isOk())
                .andExpect(jsonPath("status").value("COMMITTED"))
                .andExpect(jsonPath("imported").value(2))
                .andExpect(jsonPath("failed").value(0))
                .andReturn().getResponse().getContentAsString();
        assertThat(policies.count()).isEqualTo(before + 2);
        assertThat(policies.findByPolicyNumberIgnoreCase(first).orElseThrow().getPolicyNumber())
                .isEqualTo(first.toUpperCase(java.util.Locale.ROOT));
        assertThat(policies.existsByPolicyNumberIgnoreCase(second)).isTrue();
        assertThat(session(response).getStatus()).isEqualTo(PolicyImportSession.Status.COMMITTED);
        assertThat(session(response).getImportedCount()).isEqualTo(2);
        assertThat(session(response).getCommittedAt()).isNotNull();
        // Change only the expiry in a separate committed database operation.
        jdbcExpire(UUID.fromString(id));
        String retry = commit(id).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mapper.readTree(retry)).isEqualTo(mapper.readTree(committed));
        assertThat(policies.count()).isEqualTo(before + 2);
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private void jdbcExpire(UUID id) {
        jdbc.update("update policy_import_session set expires_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), id);
    }

    @Test
    void mixedValidityBlocksWholeImport() throws Exception {
        long before = policies.count();
        String validNumber = number();
        JsonNode response = preview(HEADER + row(validNumber, "jane@example.com") + row(number(), "invalid"));
        assertThat(response.get("canImport").asBoolean()).isFalse();
        assertThat(response.at("/summary/valid").asInt()).isEqualTo(1);
        assertThat(response.at("/summary/invalid").asInt()).isEqualTo(1);
        assertThat(response.at("/rows/1/errors/0/field").asText()).isEqualTo("email");
        commit(response.get("importId").asText()).andExpect(status().isConflict());
        assertThat(session(response).getStatus()).isEqualTo(PolicyImportSession.Status.INVALID);
        assertThat(policies.count()).isEqualTo(before);
        assertThat(policies.existsByPolicyNumberIgnoreCase(validNumber)).isFalse();
    }

    @Test
    void duplicateCreatedAfterPreviewRollsBackEarlierInsertAndSessionRemainsReady() throws Exception {
        String first = number();
        String conflict = number();
        JsonNode original = preview(HEADER + row(first, "first@example.com") + row(conflict, "second@example.com"));
        // A different import creates the second policy after the original preview.
        JsonNode competing = preview(HEADER + row(conflict, "competitor@example.com"));
        commit(competing.get("importId").asText()).andExpect(status().isOk());
        long before = policies.count();

        commit(original.get("importId").asText()).andExpect(status().isConflict());
        assertThat(policies.count()).isEqualTo(before);
        assertThat(policies.existsByPolicyNumberIgnoreCase(first)).isFalse();
        assertThat(policies.findByPolicyNumberIgnoreCase(conflict).orElseThrow().getEmail())
                .isEqualTo("competitor@example.com");
        var stored = session(original);
        assertThat(stored.getStatus()).isEqualTo(PolicyImportSession.Status.READY);
        assertThat(stored.getCommittedAt()).isNull();
        assertThat(stored.getImportedCount()).isNull();
    }

    @Test
    void databaseFailureOnLaterRowRollsBackEarlierInsert() throws Exception {
        String first = number();
        String second = number();
        // The current request constraints allow this name, but the DB varchar column does not.
        String oversizedRow = row(second, "second@example.com").replace("Jane Smith", "X".repeat(256));
        JsonNode response = preview(HEADER + row(first, "first@example.com") + oversizedRow);
        assertThat(response.get("canImport").asBoolean()).isTrue();
        long before = policies.count();
        commit(response.get("importId").asText()).andExpect(status().isConflict());
        assertThat(policies.count()).isEqualTo(before);
        assertThat(policies.existsByPolicyNumberIgnoreCase(first)).isFalse();
        assertThat(policies.existsByPolicyNumberIgnoreCase(second)).isFalse();
        assertThat(session(response).getStatus()).isEqualTo(PolicyImportSession.Status.READY);
        assertThat(session(response).getCommittedAt()).isNull();
    }

    @Test
    void rejectsExpiredMissingAndMalformedRequestsWithoutWrites() throws Exception {
        JsonNode response = preview(HEADER + row(number(), "jane@example.com"));
        jdbcExpire(UUID.fromString(response.get("importId").asText()));
        long before = policies.count();
        commit(response.get("importId").asText()).andExpect(status().isConflict())
                .andExpect(jsonPath("message").value(org.hamcrest.Matchers.containsString("expired")));
        commit(UUID.randomUUID().toString()).andExpect(status().isNotFound());
        commit("not-a-uuid").andExpect(status().isBadRequest());
        mvc.perform(post("/api/policies/import/commit").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        assertThat(policies.count()).isEqualTo(before);
    }

    @Test
    void malformedAndMissingFilesCreateNeitherSessionsNorPolicies() throws Exception {
        long policyCount = policies.count();
        long sessionCount = imports.count();
        for (String csv : new String[]{"", "wrong,headers\nA,B", HEADER + "\"unterminated"}) {
            mvc.perform(multipart("/api/policies/import/preview").file(new MockMultipartFile(
                            "file", "bad.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(multipart("/api/policies/import/preview")).andExpect(status().isBadRequest());
        assertThat(imports.count()).isEqualTo(sessionCount);
        assertThat(policies.count()).isEqualTo(policyCount);
    }

    @Test
    void concurrentCommitsOfSameSessionInsertOnlyOnce() throws Exception {
        JsonNode response = preview(HEADER + row(number(), "jane@example.com"));
        UUID id = UUID.fromString(response.get("importId").asText());
        long before = policies.count();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<PolicyImportService.CommitResponse> task = () -> {
                if (!start.await(10, TimeUnit.SECONDS)) throw new AssertionError("Start signal timed out");
                return service.commit(id);
            };
            var first = executor.submit(task);
            var second = executor.submit(task);
            start.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(second.get(10, TimeUnit.SECONDS));
        }
        assertThat(policies.count()).isEqualTo(before + 1);
        assertThat(session(response).getImportedCount()).isEqualTo(1);
    }

    @Test
    void existingCrudStillCreatesReadsUpdatesAndDeletes() throws Exception {
        String create = mvc.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON)
                        .content(policyJson(number(), "Jane Smith")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(create).get("id").asLong();
        mvc.perform(get("/api/policies/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("customerName").value("Jane Smith"));
        mvc.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(policyJson(number(), "Updated Name")))
                .andExpect(status().isOk()).andExpect(jsonPath("customerName").value("Updated Name"));
        mvc.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/policies/" + id)).andExpect(status().isNotFound());
    }

    private String policyJson(String number, String name) throws Exception {
        return mapper.writeValueAsString(java.util.Map.of(
                "policyNumber", number, "customerName", name, "email", "jane@example.com",
                "policyType", "AUTO", "coverageAmount", 10000, "premium", 100,
                "status", "ACTIVE", "effectiveDate", "2026-01-01", "renewalDate", "2027-01-01"));
    }
}
