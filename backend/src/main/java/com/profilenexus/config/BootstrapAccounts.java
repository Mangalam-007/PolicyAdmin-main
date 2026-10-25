package com.profilenexus.config;

import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Optional initial accounts, configured outside source control using password hashes. */
@Component
public class BootstrapAccounts implements ApplicationRunner {

    private final AppUserRepository repository;
    private final Environment environment;

    public BootstrapAccounts(AppUserRepository repository, Environment environment) {
        this.repository = repository;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createIfConfigured("APP_ADMIN", Role.ADMIN);
        createIfConfigured("APP_VIEWER", Role.VIEWER);
    }

    private void createIfConfigured(String prefix, Role role) {
        String username = environment.getProperty(prefix + "_USERNAME");
        String passwordHash = environment.getProperty(prefix + "_PASSWORD_HASH");

        // No bootstrap configuration means no account is created.
        if (username == null && passwordHash == null) {
            return;
        }
        if (username == null || username.isBlank() || username.length() > 255
                || passwordHash == null) {
            throw new IllegalStateException(prefix + " requires a username and an encoded password hash");
        }
        // Matches the BCrypt format produced by our delegating PasswordEncoder.
        if (!passwordHash.matches("\\{bcrypt\\}\\$2[aby]\\$(0[4-9]|[12][0-9]|3[01])\\$[./A-Za-z0-9]{53}")) {
            throw new IllegalStateException(prefix + "_PASSWORD_HASH must be a {bcrypt} encoded hash");
        }

        var existing = repository.findByUsername(username);
        if (existing.isPresent()) {
            if (existing.get().getRole() != role) {
                throw new IllegalStateException("Bootstrap account already exists with a different role");
            }
            return; // Startup does not overwrite existing passwords or roles.
        }
        repository.save(new AppUser(username, passwordHash, role));
    }
}
