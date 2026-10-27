package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Policy;
import com.profilenexus.entity.PolicyAuditEvent;
import com.profilenexus.entity.PolicyType;
import com.profilenexus.entity.PolicyStatus;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import com.profilenexus.repository.PolicyRepository;
import com.profilenexus.service.PolicyCsvParser;
import com.profilenexus.service.PolicyHistoryService;
import com.profilenexus.service.PolicyService;
import com.profilenexus.dto.PolicyRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:policy-audit-integration;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
// Real authentication and committed transactions; no test-managed rollback hides failures.
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class PolicyHistoryIntegrationTest {
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy filters;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired PolicyRepository policies;
    @Autowired JdbcTemplate jdbc;
    @Autowired PolicyHistoryService historyService;
    @Autowired PolicyService policyService;
    @Autowired PlatformTransactionManager transactionManager;
    MockMvc admin;
    String actor;

    private MockMvc anonymous() {
        return MockMvcBuilders.webAppContextSetup(context).addFilters(filters).build();
    }

    private MockMvc signIn(Role role) throws Exception {
        MockMvc mvc = anonymous();
        String username = "audit-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        users.saveAndFlush(new AppUser(username, encoder.encode(password), role));
        var tokenResponse = mvc.perform(get("/api/auth/csrf")).andReturn();
        var csrf = mapper.readTree(tokenResponse.getResponse().getContentAsString());
        var session = (MockHttpSession) tokenResponse.getRequest().getSession(false);
        var login = mvc.perform(post("/api/auth/login").session(session)
                        .header(csrf.get("headerName").asText(), csrf.get("token").asText())
                        .param("username", username).param("password", password))
                .andExpect(status().isOk()).andReturn();
        session = (MockHttpSession) login.getRequest().getSession(false);
        var freshToken = mvc.perform(get("/api/auth/csrf").session(session)).andReturn();
        csrf = mapper.readTree(freshToken.getResponse().getContentAsString());
        if (role == Role.ADMIN) actor = username;
        return MockMvcBuilders.webAppContextSetup(context).addFilters(filters)
                .defaultRequest(get("/").session(session)
                        .header(csrf.get("headerName").asText(), csrf.get("token").asText())).build();
    }

    private String requestJson(String policyNumber, String customerName) throws Exception {
        return mapper.writeValueAsString(Map.of(
                "policyNumber", policyNumber, "customerName", customerName, "email", "jane@example.com",
                "policyType", "AUTO", "coverageAmount", 10000, "premium", 100,
                "status", "ACTIVE", "effectiveDate", "2026-01-01", "renewalDate", "2027-01-01"));
    }


    @BeforeEach
    void authenticate() throws Exception {
        admin = signIn(Role.ADMIN);
    }

    private String number() {
        return "AUDIT-" + UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT);
    }

    private long create(String number) throws Exception {
        var response = admin.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "Jane Smith")))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString()).get("id").asLong();
    }

    private JsonNode history(long id) throws Exception {
        var response = admin.perform(get("/api/policies/" + id + "/history"))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString());
    }

    private long auditCount() {
        return jdbc.queryForObject("select count(*) from policy_history", Long.class);
    }

    @Test
    void lifecycleRecordsActorSnapshotsAndNewestFirstWithoutPersistenceDetails() throws Exception {
        String number = number();
        long id = create(number);
        admin.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "Updated Customer"))).andExpect(status().isOk());
        admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        JsonNode deleted = history(id);
        assertThat(deleted.get(0).get("event").asText()).isEqualTo("SOFT_DELETE");
        admin.perform(put("/api/policies/" + id + "/restore")).andExpect(status().isOk());
        JsonNode rows = history(id);
        assertThat(rows.size()).isEqualTo(4);
        assertThat(rows.findValuesAsText("event")).containsExactly("RESTORE", "SOFT_DELETE", "UPDATE", "CREATE");
        Instant previous = Instant.MAX;
        for (JsonNode row : rows) {
            assertThat(row.get("actor").asText()).isEqualTo(actor);
            Instant time = Instant.parse(row.get("occurredAt").asText());
            assertThat(time).isBeforeOrEqualTo(previous);
            previous = time;
            assertThat(row.get("after").isObject()).isTrue();
            assertThat(row.get("after").size()).isEqualTo(10);
            assertThat(row.get("after").get("policyNumber").asText()).isEqualTo(number);
            assertThat(row.has("beforeJson")).isFalse();
            assertThat(row.has("afterJson")).isFalse();
            for (String hidden : new String[]{"version", "hibernateLazyInitializer", "password", "passwordHash"}) {
                assertThat(row.findValue(hidden)).as(hidden).isNull();
            }
        }
        assertThat(rows.get(3).get("before").isNull()).isTrue();
        assertThat(rows.get(2).at("/before/customerName").asText()).isEqualTo("Jane Smith");
        assertThat(rows.get(2).at("/after/customerName").asText()).isEqualTo("Updated Customer");
        assertThat(rows.get(1).at("/before/active").asBoolean()).isTrue();
        assertThat(rows.get(1).at("/after/active").asBoolean()).isFalse();
        assertThat(rows.get(0).at("/before/active").asBoolean()).isFalse();
        assertThat(rows.get(0).at("/after/active").asBoolean()).isTrue();
    }

    @Test
    void policyRequestsCannotRetrieveAnotherPolicysHistory() throws Exception {
        String firstNumber = number();
        String secondNumber = number();
        long first = create(firstNumber);
        long second = create(secondNumber);
        for (JsonNode row : history(first)) {
            assertThat(row.at("/after/policyNumber").asText()).isEqualTo(firstNumber);
            assertThat(row.toString()).doesNotContain(secondNumber);
        }
        var response = admin.perform(get("/api/policies/" + first + "/history")
                        .param("policyId", String.valueOf(second)))
                .andExpect(status().isOk()).andReturn();
        assertThat(response.getResponse().getContentAsString()).contains(firstNumber).doesNotContain(secondNumber);
        assertThat(history(second).get(0).at("/after/policyNumber").asText()).isEqualTo(secondNumber);
    }

    @Test
    void historyRequiresAdminAndUnauthenticatedRequestsReturn401() throws Exception {
        long id = create(number());
        MockMvc viewer = signIn(Role.VIEWER);
        viewer.perform(get("/api/policies/" + id)).andExpect(status().isOk());
        viewer.perform(get("/api/policies/" + id + "/history")).andExpect(status().isForbidden());
        anonymous().perform(get("/api/policies/" + id + "/history")).andExpect(status().isUnauthorized());
        assertThat(history(id).size()).isEqualTo(1);
    }

    @Test
    void noOpUpdatesAndRepeatedDeleteRestoreDoNotCreateEvents() throws Exception {
        String number = number();
        long id = create(number);
        admin.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "Jane Smith"))).andExpect(status().isOk());
        assertThat(history(id).size()).isEqualTo(1);
        for (int i = 0; i < 2; i++) {
            admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        }
        assertThat(history(id).size()).isEqualTo(2);
        for (int i = 0; i < 2; i++) {
            admin.perform(put("/api/policies/" + id + "/restore")).andExpect(status().isOk());
        }
        assertThat(history(id).size()).isEqualTo(3);
    }

    @Test
    void missingPolicyReturns404AndExistingUnauditedPolicyReturnsEmptyList() throws Exception {
        admin.perform(get("/api/policies/" + Long.MAX_VALUE + "/history")).andExpect(status().isNotFound());
        // Simulate a policy predating audit support, without fabricating an old CREATE event.
        var existing = policies.saveAndFlush(new Policy(number(), "Old Customer", "old@example.com",
                PolicyType.AUTO, BigDecimal.TEN, BigDecimal.ONE, PolicyStatus.ACTIVE,
                LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)));
        assertThat(history(existing.getId()).isEmpty()).isTrue();
    }

    @Test
    void databaseRejectsHistoryEditsAndDeletesAndPreservesOriginal() throws Exception {
        long id = create(number());
        JsonNode before = history(id);
        long historyId = before.get(0).get("id").asLong();
        assertThatThrownBy(() -> jdbc.update("update policy_history set actor=? where id=?", "tampered", historyId))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("cannot be updated or deleted");
        assertThatThrownBy(() -> jdbc.update("delete from policy_history where id=?", historyId))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("cannot be updated or deleted");
        assertThat(history(id)).isEqualTo(before);
    }

    @Test
    void auditInsertFailureRollsBackNewPolicy() throws Exception {
        long policyCount = policies.count();
        long count = auditCount();
        String number = number();
        // Inject a real DB constraint failure, not a mocked repository exception.
        jdbc.execute("alter table policy_history add constraint reject_audit_actor check (actor <> '" + actor + "')");
        try {
            admin.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(number, "Jane Smith"))).andExpect(status().isConflict());
            assertThat(policies.count()).isEqualTo(policyCount);
            assertThat(policies.existsByPolicyNumberIgnoreCase(number)).isFalse();
            assertThat(auditCount()).isEqualTo(count);
        } finally {
            jdbc.execute("alter table policy_history drop constraint reject_audit_actor");
        }
    }

    @Test
    void auditInsertFailureRollsBackPolicyUpdate() throws Exception {
        String number = number();
        long id = create(number);
        JsonNode before = history(id);
        jdbc.execute("alter table policy_history add constraint reject_update_audit check (actor <> '"
                + actor + "' or event <> 'UPDATE')");
        try {
            admin.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                            .content(requestJson(number, "Must roll back"))).andExpect(status().isConflict());
            assertThat(policies.findById(id).orElseThrow().getCustomerName()).isEqualTo("Jane Smith");
            assertThat(history(id)).isEqualTo(before);
        } finally {
            jdbc.execute("alter table policy_history drop constraint reject_update_audit");
        }
    }

    @Test
    void policyDatabaseFailureLeavesNoAuditEvent() throws Exception {
        String number = number();
        long id = create(number);
        JsonNode before = history(id);
        admin.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "X".repeat(256)))).andExpect(status().isConflict());
        assertThat(policies.findById(id).orElseThrow().getCustomerName()).isEqualTo("Jane Smith");
        assertThat(history(id)).isEqualTo(before);
    }

    private JsonNode preview(String csv) throws Exception {
        var response = admin.perform(multipart("/api/policies/import/preview").file(new MockMultipartFile(
                        "file", "policies.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(response.getResponse().getContentAsString());
    }

    private String csvRow(String number, String name) {
        return number + "," + name + ",jane@example.com,AUTO,10000,100,ACTIVE,2026-01-01,2027-01-01\n";
    }

    @Test
    void csvCommitRecordsCreateButPreviewAndRetriesDoNotDuplicateHistory() throws Exception {
        String number = number();
        long before = auditCount();
        var preview = preview(String.join(",", PolicyCsvParser.HEADERS) + "\n" + csvRow(number, "Jane Smith"));
        assertThat(auditCount()).isEqualTo(before);
        String body = mapper.writeValueAsString(Map.of("importId", preview.get("importId").asText()));
        for (int i = 0; i < 2; i++) {
            admin.perform(post("/api/policies/import/commit").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        var saved = policies.findByPolicyNumberIgnoreCase(number).orElseThrow();
        assertThat(history(saved.getId()).size()).isEqualTo(1);
        assertThat(history(saved.getId()).get(0).get("actor").asText()).isEqualTo(actor);
        assertThat(auditCount()).isEqualTo(before + 1);
    }

    @Test
    void failedCsvCommitRollsBackAllPolicyAndHistoryInserts() throws Exception {
        String first = number();
        String second = number();
        var preview = preview(String.join(",", PolicyCsvParser.HEADERS) + "\n"
                + csvRow(first, "Jane Smith") + csvRow(second, "X".repeat(256)));
        long before = auditCount();
        admin.perform(post("/api/policies/import/commit").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("importId", preview.get("importId").asText()))))
                .andExpect(status().isConflict());
        assertThat(policies.existsByPolicyNumberIgnoreCase(first)).isFalse();
        assertThat(policies.existsByPolicyNumberIgnoreCase(second)).isFalse();
        assertThat(auditCount()).isEqualTo(before);
    }

    @Test
    void recordingRequiresAnExistingTransaction() {
        long before = auditCount();
        assertThatThrownBy(() -> historyService.record(null, PolicyAuditEvent.CREATE, null))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(auditCount()).isEqualTo(before);
    }

    @Test
    void staleWriteRollsBackItsAuditEntryWhileKeepingCommittedDeleteHistory() throws Exception {
        String number = number();
        long id = create(number);
        PolicyRequest update = mapper.readValue(requestJson(number, "Stale edit"), PolicyRequest.class);
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            assertThatThrownBy(() -> new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
                // This persistence context keeps an older entity while another transaction deletes it.
                policies.findById(id).orElseThrow();
                try {
                    executor.submit(() -> policyService.delete(id)).get(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (Exception ex) {
                    throw new AssertionError("Competing delete failed", ex);
                }
                policyService.update(id, update);
            })).isInstanceOf(ConcurrencyFailureException.class);
        }
        assertThat(policies.findById(id).orElseThrow().isActive()).isFalse();
        assertThat(policies.findById(id).orElseThrow().getCustomerName()).isEqualTo("Jane Smith");
        JsonNode rows = history(id);
        assertThat(rows.findValuesAsText("event")).containsExactly("SOFT_DELETE", "CREATE");
        assertThat(rows.get(0).get("actor").asText()).isEqualTo("SYSTEM");
    }
}
