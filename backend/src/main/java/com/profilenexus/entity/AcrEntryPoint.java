package com.profilenexus.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.web.util.pattern.PathPatternParser;

/** A reusable API action. Role grants will reference its readable identifier. */
@Entity
@Table(name = "ACR_ENTRY_POINT", uniqueConstraints = @UniqueConstraint(
        name = "uk_acr_entry_point_method_path", columnNames = {"http_method", "url_pattern"}))
public class AcrEntryPoint {

    @Id
    @Column(name = "acr_entry_id", nullable = false, updatable = false, length = 523)
    private String id;

    @Column(name = "url_pattern", nullable = false, updatable = false, length = 512)
    private String urlPattern;

    @Column(name = "http_method", nullable = false, updatable = false, length = 10)
    private String httpMethod;

    @Column(length = 255)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AcrEntryPoint() {
        // Required by JPA.
    }

    public AcrEntryPoint(String urlPattern, String httpMethod, String description) {
        Objects.requireNonNull(urlPattern, "URL pattern is required");
        if (!urlPattern.startsWith("/") || urlPattern.length() > 512
                || urlPattern.chars().anyMatch(Character::isWhitespace)
                || urlPattern.contains("?") || urlPattern.contains("#")) {
            throw new IllegalArgumentException("URL pattern must be an absolute path without query, fragment, or whitespace");
        }
        // Validate the syntax using the matcher planned for request authorization.
        new PathPatternParser().parse(urlPattern);

        String method = Objects.requireNonNull(httpMethod, "HTTP method is required").toUpperCase(Locale.ROOT);
        if (!Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS").contains(method)) {
            throw new IllegalArgumentException("Unsupported HTTP method");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("Description must not exceed 255 characters");
        }
        this.urlPattern = urlPattern;
        this.httpMethod = method;
        this.id = urlPattern + "-" + method;
        this.description = description;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public String getId() { return id; }
    public String getUrlPattern() { return urlPattern; }
    public String getHttpMethod() { return httpMethod; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
