package com.profilenexus.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demo-access;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@org.springframework.test.context.TestExecutionListeners(
        listeners = org.springframework.test.context.support.DependencyInjectionTestExecutionListener.class,
        mergeMode = org.springframework.test.context.TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class DemoAccessIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void publishedAccountsAuthenticateWithTheirAdvertisedRolesAndViewerCannotWrite() throws Exception {
        var response = mvc.perform(get("/api/auth/demo-accounts"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(2)).andReturn();
        var accounts = mapper.readTree(response.getResponse().getContentAsString());
        for (var account : accounts) {
            var csrfResult = mvc.perform(get("/api/auth/csrf")).andReturn();
            var csrf = mapper.readTree(csrfResult.getResponse().getContentAsString());
            var session = (MockHttpSession) csrfResult.getRequest().getSession(false);
            var login = mvc.perform(post("/api/auth/login").session(session)
                            .header(csrf.get("headerName").asText(), csrf.get("token").asText())
                            .param("username", account.get("username").asText())
                            .param("password", account.get("password").asText()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("authorities[0]").value("ROLE_" + account.get("role").asText()))
                    .andReturn();
            session = (MockHttpSession) login.getRequest().getSession(false);
            mvc.perform(get("/api/policies").session(session)).andExpect(status().isOk());
            if (account.get("role").asText().equals("VIEWER")) {
                csrfResult = mvc.perform(get("/api/auth/csrf").session(session)).andReturn();
                csrf = mapper.readTree(csrfResult.getResponse().getContentAsString());
                mvc.perform(delete("/api/policies/1").session(session)
                                .header(csrf.get("headerName").asText(), csrf.get("token").asText()))
                        .andExpect(status().isForbidden());
            }
        }
    }
}
