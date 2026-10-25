package com.profilenexus.service;

import com.profilenexus.dto.RegistrationRequest;
import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {

    private final AppUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    public RegistrationService(AppUserRepository repository, PasswordEncoder passwordEncoder,
                               Validator validator) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    /** Safe response data: never return the password or its hash. */
    public record RegisteredUser(Long id, String username, Role role) {}

    public static class DuplicateUsernameException extends DataIntegrityViolationException {
        public DuplicateUsernameException() {
            super("Username is already registered");
        }
    }

    @Transactional
    public RegisteredUser register(RegistrationRequest request) {
        Objects.requireNonNull(request, "registration request is required");
        var violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException("Invalid registration request", violations);
        }

        // Usernames are case-sensitive, matching the existing login lookup.
        if (repository.findByUsername(request.username()).isPresent()) {
            throw new DuplicateUsernameException();
        }

        String passwordHash = passwordEncoder.encode(request.password());
        AppUser account = new AppUser(request.username(), passwordHash, Role.VIEWER);
        // Flush now so the database unique constraint catches concurrent registrations.
        // Its DataIntegrityViolationException maps to HTTP 409 in our existing handler.
        repository.saveAndFlush(account);

        return new RegisteredUser(account.getId(), account.getUsername(), account.getRole());
    }
}
