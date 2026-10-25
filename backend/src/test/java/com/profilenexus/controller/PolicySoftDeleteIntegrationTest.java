package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Policy;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import com.profilenexus.repository.PolicyRepository;
import com.profilenexus.service.PolicyCsvParser;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:policy-soft-delete;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class PolicySoftDeleteIntegrationTest {
    @Autowired WebApplicationContext context;
    @Autowired FilterChainProxy filters;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired PolicyRepository policies;
    @Autowired EntityManagerFactory entityManagers;
    MockMvc admin;
    JsonNode original;
    long id;
    String number;

    private MockMvc anonymous() {
        return MockMvcBuilders.webAppContextSetup(context).addFilters(filters).build();
    }

    private MockMvc signIn(Role role) throws Exception {
        MockMvc mvc = anonymous();
        String username = "soft-delete-" + UUID.randomUUID();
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
    void createPolicy() throws Exception {
        admin = signIn(Role.ADMIN);
        number = "SOFT-" + UUID.randomUUID().toString().toUpperCase(java.util.Locale.ROOT);
        var result = admin.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "Jane Smith")))
                .andExpect(status().isCreated()).andExpect(jsonPath("active").value(true)).andReturn();
        original = mapper.readTree(result.getResponse().getContentAsString());
        id = original.get("id").asLong();
    }

    @Test
    void deleteRetainsRowAndRestorePreservesBusinessData() throws Exception {
        long before = policies.count();
        admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        assertThat(policies.count()).isEqualTo(before);
        assertThat(policies.findById(id).orElseThrow().isActive()).isFalse();
        admin.perform(get("/api/policies").param("policyNumber", number))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        admin.perform(get("/api/policies/" + id)).andExpect(status().isNotFound());
        admin.perform(get("/api/policies/deleted").param("policyNumber", number)
                        .param("sort", "policyNumber,desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id)).andExpect(jsonPath("$[0].active").value(false));
        admin.perform(get("/api/policies/deleted/" + id)).andExpect(status().isOk());
        var restored = admin.perform(put("/api/policies/" + id + "/restore"))
                .andExpect(status().isOk()).andExpect(jsonPath("active").value(true)).andReturn();
        var data = mapper.readTree(restored.getResponse().getContentAsString());
        for (String field : new String[]{"id", "policyNumber", "customerName", "email", "policyType",
                "status", "effectiveDate", "renewalDate", "createdAt"}) {
            assertThat(data.get(field)).as(field).isEqualTo(original.get(field));
        }
        for (String field : new String[]{"coverageAmount", "premium"}) {
            assertThat(data.get(field).decimalValue()).as(field)
                    .isEqualByComparingTo(original.get(field).decimalValue());
        }
        admin.perform(get("/api/policies").param("policyNumber", number))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        admin.perform(get("/api/policies/deleted/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void deletedPolicyCannotBeUpdatedOrItsNumberReusedIncludingCsv() throws Exception {
        admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        admin.perform(put("/api/policies/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number, "Changed")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("message").value(org.hamcrest.Matchers.containsString("Restore")));
        admin.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson(number.toLowerCase(java.util.Locale.ROOT), "Duplicate")))
                .andExpect(status().isConflict());
        String csv = String.join(",", PolicyCsvParser.HEADERS) + "\n" + number
                + ",Jane Smith,jane@example.com,AUTO,10000,100,ACTIVE,2026-01-01,2027-01-01\n";
        admin.perform(multipart("/api/policies/import/preview").file(new MockMultipartFile(
                        "file", "policies.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isOk()).andExpect(jsonPath("canImport").value(false))
                .andExpect(jsonPath("rows[0].errors[0].field").value("policyNumber"));
        var stored = policies.findById(id).orElseThrow();
        assertThat(stored.getCustomerName()).isEqualTo("Jane Smith");
        assertThat(stored.isActive()).isFalse();
    }

    @Test
    void repeatedDeleteAndRestoreAreSafeAndMissingIdsReturn404() throws Exception {
        for (int i = 0; i < 2; i++) {
            admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        }
        for (int i = 0; i < 2; i++) {
            admin.perform(put("/api/policies/" + id + "/restore"))
                    .andExpect(status().isOk()).andExpect(jsonPath("active").value(true));
        }
        admin.perform(put("/api/policies/" + Long.MAX_VALUE + "/restore")).andExpect(status().isNotFound());
        admin.perform(get("/api/policies/deleted/" + Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    void viewerCannotAccessDeletedPoliciesOrRestoreThem() throws Exception {
        admin.perform(delete("/api/policies/" + id)).andExpect(status().isNoContent());
        var viewer = signIn(Role.VIEWER);
        viewer.perform(get("/api/policies/deleted")).andExpect(status().isForbidden());
        viewer.perform(get("/api/policies/deleted/" + id)).andExpect(status().isForbidden());
        viewer.perform(put("/api/policies/" + id + "/restore")).andExpect(status().isForbidden());
        assertThat(policies.findById(id).orElseThrow().isActive()).isFalse();
    }

    @Test
    void anonymousRestoreIsRejectedEvenWithValidCsrf() throws Exception {
        var mvc = anonymous();
        var response = mvc.perform(get("/api/auth/csrf")).andReturn();
        var csrf = mapper.readTree(response.getResponse().getContentAsString());
        mvc.perform(put("/api/policies/" + id + "/restore")
                        .session((MockHttpSession) response.getRequest().getSession(false))
                        .header(csrf.get("headerName").asText(), csrf.get("token").asText()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staleUpdateCannotOverwriteCommittedSoftDeletion() {
        // Two independent persistence contexts read the same version before either writes.
        try (var first = entityManagers.createEntityManager(); var second = entityManagers.createEntityManager()) {
            first.getTransaction().begin();
            second.getTransaction().begin();
            try {
                Policy deleting = first.find(Policy.class, id);
                Policy editing = second.find(Policy.class, id);
                deleting.softDelete();
                first.getTransaction().commit();
                editing.setCustomerName("Stale change");
                assertThatThrownBy(second::flush).isInstanceOf(OptimisticLockException.class);
            } finally {
                if (first.getTransaction().isActive()) first.getTransaction().rollback();
                if (second.getTransaction().isActive()) second.getTransaction().rollback();
            }
        }
        var stored = policies.findById(id).orElseThrow();
        assertThat(stored.isActive()).isFalse();
        assertThat(stored.getCustomerName()).isEqualTo("Jane Smith");
    }
}
