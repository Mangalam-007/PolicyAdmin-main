package com.profilenexus.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.profilenexus.dto.ApiError;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    private final ObjectMapper objectMapper;

    public SecurityConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(Customizer.withDefaults())
                .requestCache(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**", "/favicon.ico")
                            .permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/auth/demo-accounts").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/policies/{id}/history")
                            .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/policies/deleted", "/api/policies/deleted/**")
                            .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/policies", "/api/policies/**")
                            .hasAnyRole("VIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/policies", "/api/policies/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/policies/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/policies/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "Sign in is required"))
                        .accessDeniedHandler((request, response, exception) -> {
                            var authentication = SecurityContextHolder.getContext().getAuthentication();
                            boolean anonymous = authentication == null
                                    || new AuthenticationTrustResolverImpl().isAnonymous(authentication);
                            writeError(response, anonymous ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN,
                                    anonymous ? "Sign in is required"
                                            : "Access denied. Check your permissions and CSRF token.");
                        }))
                .formLogin(login -> login
                        .loginPage("/api/auth/login")
                        .loginProcessingUrl("/api/auth/login")
                        .successHandler((request, response, authentication) -> {
                            response.setContentType("application/json");
                            objectMapper.writeValue(response.getOutputStream(), Map.of(
                                    "username", authentication.getName(),
                                    "authorities", authentication.getAuthorities().stream()
                                            .map(authority -> authority.getAuthority()).toList()));
                        })
                        .failureHandler((request, response, exception) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "Invalid username or password")))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        return http.build();
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/json");
        objectMapper.writeValue(response.getOutputStream(), new ApiError(
                status.value(), status.getReasonPhrase(), message, null));
    }
}
