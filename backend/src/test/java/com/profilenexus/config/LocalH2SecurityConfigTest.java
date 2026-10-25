package com.profilenexus.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:local-console-security;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles({"test", "local"})
@Import(LocalH2SecurityConfigTest.ConsoleProbe.class)
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class LocalH2SecurityConfigTest {
    @Autowired MockMvc mvc;

    // MockMvc does not dispatch to H2's servlet. A test-only endpoint exercises
    // the console filter chain without opening a port or modifying the database.
    @RestController
    static class ConsoleProbe {
        @RequestMapping("/h2-console/security-probe")
        ResponseEntity<Void> probe() {
            return ResponseEntity.noContent().build();
        }
    }

    @Test
    void consoleAllowsAnonymousGetWithSameOriginFrames() throws Exception {
        mvc.perform(get("/h2-console/security-probe"))
                .andExpect(status().isNoContent()).andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
    }

    @Test
    void consoleFormsDoNotRequireSpringCsrf() throws Exception {
        mvc.perform(post("/h2-console/security-probe")).andExpect(status().isNoContent());
    }

    @Test
    void policyApiRemainsProtectedUnderLocalProfile() throws Exception {
        mvc.perform(get("/api/policies")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/policies").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
