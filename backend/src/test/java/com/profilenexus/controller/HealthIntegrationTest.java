package com.profilenexus.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:health-integration;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(HealthIntegrationTest.DatabaseFailureConfiguration.class)
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class HealthIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ProbeDataSource database;
    @Autowired ApplicationContext context;

    @AfterEach
    void restoreDatabaseAndReadiness() {
        database.unavailable.set(false);
        AvailabilityChangeEvent.publish(context, ReadinessState.ACCEPTING_TRAFFIC);
    }

    private void assertStatusOnly(String path, int httpStatus, Status healthStatus) throws Exception {
        var response = mvc.perform(get(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().is(httpStatus))
                .andExpect(content().contentTypeCompatibleWith("application/json")).andReturn();
        Map<String, Object> expected = path.split("\\?")[0].equals("/actuator/health")
                ? Map.of("status", healthStatus.getCode(), "groups", java.util.List.of("liveness", "readiness"))
                : Map.of("status", healthStatus.getCode());
        assertThat(mapper.readTree(response.getResponse().getContentAsString()))
                .isEqualTo(mapper.valueToTree(expected));
        assertThat(response.getRequest().getSession(false)).isNull();
    }

    @Test
    void anonymousResponsesContainOnlyStatusAndPublicGroupNames() throws Exception {
        assertStatusOnly("/actuator/health", 200, Status.UP);
        assertStatusOnly("/actuator/health/liveness", 200, Status.UP);
        assertStatusOnly("/actuator/health/readiness", 200, Status.UP);
    }

    @Test
    void readinessReallyAcquiresADatabaseConnectionButLivenessDoesNot() throws Exception {
        int before = database.attempts.get();
        assertStatusOnly("/actuator/health/liveness", 200, Status.UP);
        assertThat(database.attempts.get()).isEqualTo(before);
        assertStatusOnly("/actuator/health/readiness", 200, Status.UP);
        assertThat(database.attempts.get()).isGreaterThan(before);
    }

    @Test
    void databaseFailureMakesReadiness503ButLeavesLivenessUpAndCanRecover() throws Exception {
        database.unavailable.set(true);
        assertStatusOnly("/actuator/health/readiness", 503, Status.DOWN);
        assertStatusOnly("/actuator/health", 503, Status.DOWN);
        assertStatusOnly("/actuator/health/liveness", 200, Status.UP);
        database.unavailable.set(false);
        assertStatusOnly("/actuator/health/readiness", 200, Status.UP);
    }

    @Test
    void refusingTrafficChangesReadinessEvenWhenDatabaseIsHealthy() throws Exception {
        AvailabilityChangeEvent.publish(context, ReadinessState.REFUSING_TRAFFIC);
        assertStatusOnly("/actuator/health/readiness", 503, Status.OUT_OF_SERVICE);
        assertStatusOnly("/actuator/health/liveness", 200, Status.UP);
    }

    @Test
    void queryParametersCannotEnableHealthDetails() throws Exception {
        assertStatusOnly("/actuator/health?show-details=always&show-components=always", 200, Status.UP);
        database.unavailable.set(true);
        assertStatusOnly("/actuator/health/readiness?show-details=always", 503, Status.DOWN);
    }

    @Test
    void otherActuatorAndComponentUrlsRemainProtected() throws Exception {
        for (String path : new String[]{"/actuator", "/actuator/env", "/actuator/configprops",
                "/actuator/metrics", "/actuator/health/db", "/actuator/health/readiness/db"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/policies")).andExpect(status().isUnauthorized());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseFailureConfiguration {
        @Bean(destroyMethod = "close")
        ProbeDataSource dataSource(DataSourceProperties properties) {
            return new ProbeDataSource(properties.initializeDataSourceBuilder()
                    .type(HikariDataSource.class).build());
        }
    }

    // Keep real H2/JPA transactions at startup; fail only connection acquisition during a test.
    static class ProbeDataSource extends DelegatingDataSource implements AutoCloseable {
        final AtomicBoolean unavailable = new AtomicBoolean();
        final AtomicInteger attempts = new AtomicInteger();
        private final HikariDataSource pool;

        ProbeDataSource(HikariDataSource pool) {
            super(pool);
            this.pool = pool;
        }

        private void checkAvailability() throws SQLException {
            attempts.incrementAndGet();
            if (unavailable.get()) {
                throw new SQLTransientConnectionException("Simulated datastore connection failure");
            }
        }

        @Override
        public Connection getConnection() throws SQLException {
            checkAvailability();
            return super.getConnection();
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            checkAvailability();
            return super.getConnection(username, password);
        }

        @Override
        public void close() {
            pool.close();
        }
    }
}
