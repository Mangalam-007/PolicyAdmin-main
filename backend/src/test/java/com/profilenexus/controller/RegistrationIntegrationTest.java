package com.profilenexus.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:registration-integration;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class RegistrationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;

    private record Client(MockHttpSession session, String header, String token) {}

    private Client client() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode csrf = mapper.readTree(response.getResponse().getContentAsString());
        return new Client((MockHttpSession) response.getRequest().getSession(false),
                csrf.get("headerName").asText(), csrf.get("token").asText());
    }

    private org.springframework.test.web.servlet.ResultActions register(Client client, Map<String, String> body)
            throws Exception {
        return mvc.perform(post("/api/auth/register").session(client.session())
                .header(client.header(), client.token()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }

    @Test
    void createsViewerWithHashedPasswordAndCanThenLogIn() throws Exception {
        Client client = client();
        String username = "user-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        register(client, Map.of("username", username, "password", password))
                .andExpect(status().isCreated()).andExpect(jsonPath("username").value(username))
                .andExpect(jsonPath("role").value("VIEWER"))
                .andExpect(jsonPath("password").doesNotExist()).andExpect(jsonPath("passwordHash").doesNotExist());
        var account = users.findByUsername(username).orElseThrow();
        assertThat(account.getPasswordHash()).isNotEqualTo(password).startsWith("{bcrypt}");
        assertThat(encoder.matches(password, account.getPasswordHash())).isTrue();
        // Registration does not implicitly authenticate the caller.
        mvc.perform(get("/api/auth/me").session(client.session())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").session(client.session()).header(client.header(), client.token())
                        .param("username", username).param("password", password))
                .andExpect(status().isOk()).andExpect(jsonPath("authorities[0]").value("ROLE_VIEWER"));
    }

    @Test
    void duplicateUsernameReturns409WithoutChangingOriginalAccount() throws Exception {
        Client client = client();
        String username = "user-" + UUID.randomUUID();
        register(client, Map.of("username", username, "password", UUID.randomUUID().toString()))
                .andExpect(status().isCreated());
        String originalHash = users.findByUsername(username).orElseThrow().getPasswordHash();
        long before = users.count();
        register(client, Map.of("username", username, "password", UUID.randomUUID().toString()))
                .andExpect(status().isConflict());
        assertThat(users.count()).isEqualTo(before);
        assertThat(users.findByUsername(username).orElseThrow().getPasswordHash()).isEqualTo(originalHash);
    }

    @Test
    void invalidInputAndOversizedUtf8PasswordReturn400WithoutSaving() throws Exception {
        Client client = client();
        long before = users.count();
        for (var body : java.util.List.of(
                Map.<String, String>of(),
                Map.of("username", "bad name", "password", UUID.randomUUID().toString()),
                Map.of("username", "valid-name", "password", "short"),
                Map.of("username", "valid-name", "password", "\u00e9".repeat(37)))) {
            register(client, body).andExpect(status().isBadRequest());
        }
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void clientCannotChooseAdminRole() throws Exception {
        Client client = client();
        String username = "user-" + UUID.randomUUID();
        register(client, Map.of("username", username, "password", UUID.randomUUID().toString(), "role", "ADMIN"))
                .andExpect(status().isCreated()).andExpect(jsonPath("role").value("VIEWER"));
        assertThat(users.findByUsername(username).orElseThrow().getRole()).isEqualTo(Role.VIEWER);
    }

    @Test
    void csrfRequiredAndMalformedJsonRejected() throws Exception {
        Client client = client();
        long before = users.count();
        mvc.perform(post("/api/auth/register").session(client.session()).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("username", "new-user", "password", UUID.randomUUID().toString()))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").session(client.session()).header(client.header(), client.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
        assertThat(users.count()).isEqualTo(before);
    }
}
