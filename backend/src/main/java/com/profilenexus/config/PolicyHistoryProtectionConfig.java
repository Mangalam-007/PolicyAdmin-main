package com.profilenexus.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class PolicyHistoryProtectionConfig {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public ApplicationRunner protectPolicyHistory(JdbcTemplate jdbc) {
        // Hibernate creates the table before application runners execute.
        // This trigger is H2-specific, matching the application's current database.
        return args -> jdbc.execute("""
                CREATE TRIGGER IF NOT EXISTS policy_history_append_only
                BEFORE UPDATE, DELETE ON policy_history
                FOR EACH ROW
                AS $$
                org.h2.api.Trigger create() {
                    return new org.h2.api.Trigger() {
                        public void fire(java.sql.Connection connection,
                                         Object[] oldRow, Object[] newRow)
                                throws java.sql.SQLException {
                            throw new java.sql.SQLException(
                                    "Policy history entries cannot be updated or deleted", "45000");
                        }
                    };
                }
                $$
                """);
    }
}
