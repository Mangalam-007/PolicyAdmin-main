package com.profilenexus.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import ch.qos.logback.core.OutputStreamAppender;
import ch.qos.logback.core.encoder.Encoder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.HandlerMapping;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:request-logging;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class RequestLoggingIntegrationTest {
    @Autowired MockMvc mvc;
    final ObjectMapper mapper = new ObjectMapper();
    final List<String> lines = new ArrayList<>();
    LoggerContext encodingContext;
    Logger root;
    AppenderBase<ILoggingEvent> capture;
    Map<String, String> previousMdc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void captureProductionJson() throws Exception {
        previousMdc = MDC.getCopyOfContextMap();
        MDC.clear();
        // Load the actual production configuration, not a test-only imitation of its pattern.
        encodingContext = new LoggerContext();
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(encodingContext);
        configurator.doConfigure(getClass().getResource("/logback-spring.xml"));
        var console = (OutputStreamAppender<ILoggingEvent>) encodingContext
                .getLogger(Logger.ROOT_LOGGER_NAME).getAppender("JSON_CONSOLE");
        Encoder<ILoggingEvent> encoder = console.getEncoder();
        root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        capture = new AppenderBase<>() {
            @Override
            protected void append(ILoggingEvent event) {
                event.prepareForDeferredProcessing();
                lines.add(new String(encoder.encode(event), StandardCharsets.UTF_8));
            }
        };
        capture.setContext(root.getLoggerContext());
        capture.start();
        root.addAppender(capture);
    }

    @AfterEach
    void cleanup() {
        if (root != null && capture != null) root.detachAppender(capture);
        if (capture != null) capture.stop();
        if (encodingContext != null) encodingContext.stop();
        if (previousMdc == null) MDC.clear();
        else MDC.setContextMap(previousMdc);
    }

    private List<JsonNode> events() throws Exception {
        var result = new ArrayList<JsonNode>();
        for (String line : lines) {
            JsonNode node = mapper.readTree(line);
            if (node.path("event").asText().equals("request_completed")) result.add(node);
        }
        return result;
    }

    private void invoke(MockHttpServletRequest request, MockHttpServletResponse response,
                        jakarta.servlet.FilterChain work) throws Exception {
        new RequestIdFilter().doFilter(request, response, (req, res) ->
                new RequestLoggingFilter().doFilter(req, res, work));
    }

    @Test
    void healthRequestReturnsIdAndLogsNumericStatusAndDuration() throws Exception {
        var result = mvc.perform(get("/actuator/health/liveness").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andReturn();
        String id = result.getResponse().getHeader("X-Request-ID");
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
        var summaries = events();
        assertThat(summaries).hasSize(1);
        JsonNode event = summaries.getFirst();
        assertThat(event.get("requestId").asText()).isEqualTo(id);
        assertThat(event.get("route").asText()).isEqualTo("/actuator/health/liveness");
        assertThat(event.get("method").asText()).isEqualTo("GET");
        assertThat(event.get("status").isIntegralNumber()).isTrue();
        assertThat(event.get("status").asInt()).isEqualTo(200);
        assertThat(event.get("durationMs").isIntegralNumber()).isTrue();
        assertThat(event.get("durationMs").asLong()).isGreaterThanOrEqualTo(0);
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void validSuppliedUuidIsCanonicalizedAndPropagated() throws Exception {
        String id = UUID.randomUUID().toString();
        mvc.perform(get("/actuator/health/liveness").header("X-Request-ID", id.toUpperCase(java.util.Locale.ROOT)))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("X-Request-ID", id));
        assertThat(events().getFirst().get("requestId").asText()).isEqualTo(id);
    }

    @Test
    void untrustedOrOversizedIdsAreReplacedRatherThanLogged() throws Exception {
        for (String supplied : List.of("password-secret", "bad\r\nforged-log", "X".repeat(10000))) {
            var request = new MockHttpServletRequest("GET", "/api/policies");
            request.addHeader("X-Request-ID", supplied);
            var response = new MockHttpServletResponse();
            invoke(request, response, (req, res) -> {});
            String id = response.getHeader("X-Request-ID");
            assertThat(UUID.fromString(id).toString()).isEqualTo(id);
            assertThat(id).isNotEqualTo(supplied);
        }
        assertThat(events()).hasSize(3);
        assertThat(String.join("", lines)).doesNotContain("password-secret", "forged-log", "XXXX");
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void sequentialRequestsOnSameThreadHaveDistinctIdsAndNoMdcLeak() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
            assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        }
        var summaries = events();
        assertThat(summaries).hasSize(2);
        assertThat(summaries.get(0).get("requestId")).isNotEqualTo(summaries.get(1).get("requestId"));
    }

    @Test
    void sameIdAppearsAcrossLogsProducedWithinTheRequest() throws Exception {
        var response = new MockHttpServletResponse();
        invoke(new MockHttpServletRequest("GET", "/api/policies"), response, (req, res) -> {
            LoggerFactory.getLogger("com.profilenexus.controller.TestController").info("controller work");
            LoggerFactory.getLogger("com.profilenexus.service.TestService").info("service work");
        });
        assertThat(lines).hasSize(3);
        for (String line : lines) {
            assertThat(mapper.readTree(line).get("requestId").asText())
                    .isEqualTo(response.getHeader("X-Request-ID"));
        }
    }

    @Test
    void escapingExceptionLogs500AndRestoresExistingContext() throws Exception {
        Map<String, String> parent = Map.of("requestId", UUID.randomUUID().toString(), "event", "outer_event");
        MDC.setContextMap(parent);
        var request = new MockHttpServletRequest("PUT", "/api/policies/12345");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/policies/{id}");
        ServletException failure = new ServletException("secret-exception-detail");
        assertThatThrownBy(() -> invoke(request, new MockHttpServletResponse(), (req, res) -> { throw failure; }))
                .isSameAs(failure);
        assertThat(MDC.getCopyOfContextMap()).isEqualTo(parent);
        JsonNode event = events().getFirst();
        assertThat(event.get("status").asInt()).isEqualTo(500);
        assertThat(event.get("level").asText()).isEqualTo("WARN");
        assertThat(event.get("route").asText()).isEqualTo("/api/policies/{id}");
        assertThat(String.join("", lines)).doesNotContain("secret-exception-detail", "12345");
    }

    @Test
    void securityRejectionIsLoggedWithItsActualStatus() throws Exception {
        mvc.perform(get("/api/policies").queryParam("email", "private-customer@example.com"))
                .andExpect(status().isUnauthorized());
        JsonNode event = events().getFirst();
        assertThat(event.get("status").asInt()).isEqualTo(401);
        assertThat(event.get("route").asText()).isEqualTo("/api/policies");
        assertThat(String.join("", lines)).doesNotContain("private-customer@example.com");
    }

    @Test
    void requestBodyHeadersUnknownPathsAndUnapprovedMdcAreNotLogged() throws Exception {
        var request = new MockHttpServletRequest("POST", "/private-user@example.com");
        request.setQueryString("password=query-secret");
        request.setContent("{\"password\":\"body-secret\"}".getBytes(StandardCharsets.UTF_8));
        request.addHeader("Authorization", "Bearer token-secret");
        request.addHeader("Cookie", "JSESSIONID=cookie-secret");
        invoke(request, new MockHttpServletResponse(), (req, res) -> {
            MDC.put("password", "mdc-secret");
            LoggerFactory.getLogger("com.profilenexus.Test").warn(
                    "literal-secret {}", "argument-secret", new IllegalStateException("throwable-secret"));
        });
        assertThat(events().getFirst().get("route").asText()).isEqualTo("unmatched");
        String output = String.join("", lines);
        assertThat(output).doesNotContain("private-user@example.com", "query-secret", "body-secret", "token-secret",
                "cookie-secret", "mdc-secret", "literal-secret", "argument-secret", "throwable-secret");
        // The filter removes only its own fields; unrelated MDC belongs to its caller.
        MDC.remove("password");
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void jsonEscapesUntrustedFieldsAndMissingNumericValuesRemainValidNulls() throws Exception {
        MDC.put("event", "bad\"\nevent");
        MDC.put("method", "GET\"\ninjected");
        MDC.put("route", "/bad\"\nroute");
        MDC.put("status", "oops");
        MDC.put("durationMs", "not-a-number");
        LoggerFactory.getLogger("com.profilenexus.Test").info("ignored");
        assertThat(lines).hasSize(1);
        JsonNode row = mapper.readTree(lines.getFirst());
        assertThat(row.get("status").isNull()).isTrue();
        assertThat(row.get("durationMs").isNull()).isTrue();
        assertThat(row.get("route").asText()).doesNotContain("\"", "\n");
        MDC.clear();
    }
}
