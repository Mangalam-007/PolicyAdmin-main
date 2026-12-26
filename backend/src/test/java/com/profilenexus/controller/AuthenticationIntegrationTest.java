package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:auth-integration;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class AuthenticationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    private String admin;
    private String viewer;
    private String password;

    @BeforeEach
    void createAccounts() {
        String suffix = UUID.randomUUID().toString();
        admin = "admin-" + suffix;
        viewer = "viewer-" + suffix;
        password = UUID.randomUUID().toString();
        users.save(new AppUser(admin, encoder.encode(password), Role.ADMIN));
        users.save(new AppUser(viewer, encoder.encode(password), Role.VIEWER));
    }

    private record Client(MockHttpSession session, String header, String token) {}

    private Client csrf(MockHttpSession session) throws Exception {
        var request = get("/api/auth/csrf");
        if (session != null) request.session(session);
        var response = mvc.perform(request).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();
        JsonNode json = mapper.readTree(response.getResponse().getContentAsString());
        return new Client((MockHttpSession) response.getRequest().getSession(false),
                json.get("headerName").asText(), json.get("token").asText());
    }

    private Client login(String username) throws Exception {
        Client anonymous = csrf(null);
        var result = mvc.perform(post("/api/auth/login").session(anonymous.session())
                        .header(anonymous.header(), anonymous.token())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", username).param("password", password))
                .andExpect(status().isOk()).andExpect(jsonPath("username").value(username))
                .andExpect(jsonPath("password").doesNotExist())
                .andExpect(jsonPath("passwordHash").doesNotExist()).andReturn();
        return csrf((MockHttpSession) result.getRequest().getSession(false));
    }

    private String policyBody() throws Exception {
        return mapper.writeValueAsString(Map.of(
                "policyNumber", "AUTH-" + UUID.randomUUID(), "customerName", "Test Account",
                "email", "test@example.com", "policyType", "AUTO", "coverageAmount", 10000,
                "premium", 100, "status", "ACTIVE", "effectiveDate", "2026-01-01", "renewalDate", "2027-01-01"));
    }

    @Test
    void publicDemoAccountsAreAbsentOutsideDemoProfile() throws Exception {
        mvc.perform(get("/api/auth/demo-accounts")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(users.findByUsername("demo-admin")).isEmpty();
        assertThat(users.findByUsername("demo-viewer")).isEmpty();
    }

    @Test
    void anonymousProtectedRequestsReturnJson401() throws Exception {
        mvc.perform(get("/api/policies")).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("status").value(401));
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/policies").contentType(MediaType.APPLICATION_JSON).content(policyBody()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void successfulLoginCreatesSessionAndCurrentUserDoesNotExposeCredentials() throws Exception {
        Client client = login(admin);
        mvc.perform(get("/api/auth/me").session(client.session())).andExpect(status().isOk())
                .andExpect(jsonPath("username").value(admin))
                .andExpect(jsonPath("authorities[0]").value("ROLE_ADMIN"))
                .andExpect(jsonPath("passwordHash").doesNotExist())
                .andExpect(jsonPath("password").doesNotExist());
        mvc.perform(get("/api/policies").session(client.session())).andExpect(status().isOk());
    }

    @Test
    void badPasswordAndUnknownUserReturnSameGeneric401() throws Exception {
        Client client = csrf(null);
        for (String username : new String[]{admin, "unknown-" + UUID.randomUUID()}) {
            mvc.perform(post("/api/auth/login").session(client.session())
                            .header(client.header(), client.token()).param("username", username)
                            .param("password", UUID.randomUUID().toString()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("message").value("Invalid username or password"));
        }
        mvc.perform(get("/api/auth/me").session(client.session())).andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCanReadButCannotWriteOrImportEvenWithValidCsrfToken() throws Exception {
        Client client = login(viewer);
        mvc.perform(get("/api/policies").session(client.session())).andExpect(status().isOk());
        mvc.perform(post("/api/policies").session(client.session()).header(client.header(), client.token())
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("status").value(403));
        mvc.perform(put("/api/policies/1").session(client.session()).header(client.header(), client.token())
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/policies/1").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isForbidden());
        for (String action : new String[]{"preview", "commit"}) {
            mvc.perform(post("/api/policies/import/" + action).session(client.session())
                            .header(client.header(), client.token())).andExpect(status().isForbidden());
        }
    }

    @Test
    void adminCanCreateReadUpdateAndDeleteWithCsrf() throws Exception {
        Client client = login(admin);
        var created = mvc.perform(post("/api/policies").session(client.session())
                        .header(client.header(), client.token()).contentType(MediaType.APPLICATION_JSON).content(policyBody()))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/policies/" + id).session(client.session())).andExpect(status().isOk());
        mvc.perform(put("/api/policies/" + id).session(client.session()).header(client.header(), client.token())
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody()))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/policies/" + id).session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/policies/" + id).session(client.session())).andExpect(status().isNotFound());
    }

    @Test
    void csrfIsRequiredForLoginWritesAndLogout() throws Exception {
        mvc.perform(post("/api/auth/login").param("username", admin).param("password", password))
                .andExpect(status().isUnauthorized());
        Client client = login(admin);
        mvc.perform(post("/api/policies").session(client.session()).contentType(MediaType.APPLICATION_JSON)
                        .content(policyBody())).andExpect(status().isForbidden());
        mvc.perform(post("/api/policies").session(client.session()).header(client.header(), "invalid")
                        .contentType(MediaType.APPLICATION_JSON).content(policyBody())).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").session(client.session())).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(client.session())).andExpect(status().isOk());
    }

    @Test
    void logoutInvalidatesSessionAndRemovesAccess() throws Exception {
        Client client = login(admin);
        mvc.perform(post("/api/auth/logout").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isNoContent());
        assertThat(client.session().isInvalid()).isTrue();
        mvc.perform(get("/api/policies").cookie(new jakarta.servlet.http.Cookie("JSESSIONID", client.session().getId())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordsAreHashedAndExcludedFromEntityJson() throws Exception {
        AppUser account = users.findByUsername(admin).orElseThrow();
        assertThat(account.getPasswordHash()).startsWith("{bcrypt}").isNotEqualTo(password);
        assertThat(encoder.matches(password, account.getPasswordHash())).isTrue();
        String json = mapper.writeValueAsString(account);
        assertThat(json).doesNotContain("passwordHash", password, account.getPasswordHash());
    }
}
