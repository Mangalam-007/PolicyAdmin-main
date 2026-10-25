package com.profilenexus.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

/** Public registration input. Roles are assigned by the backend, never by this request. */
public record RegistrationRequest(
        @NotBlank(message = "username is required")
        @Size(min = 3, max = 64, message = "username must contain 3 to 64 characters")
        @Pattern(regexp = "[A-Za-z0-9._-]+",
                message = "username may contain only letters, numbers, dots, underscores, and hyphens")
        String username,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(message = "password is required")
        @Size(min = 12, max = 72, message = "password must contain 12 to 72 characters")
        String password
) {
    // BCrypt limits passwords by UTF-8 bytes, which can exceed the character count.
    @JsonIgnore
    @AssertTrue(message = "password must not exceed 72 UTF-8 bytes")
    public boolean isPasswordWithinByteLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @Override
    public String toString() {
        return "RegistrationRequest[username=" + username + ", password=[REDACTED]]";
    }
}
