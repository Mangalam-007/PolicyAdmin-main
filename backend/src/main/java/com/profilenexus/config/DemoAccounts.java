package com.profilenexus.config;

import com.profilenexus.entity.AppUser;
import com.profilenexus.entity.Role;
import com.profilenexus.repository.AppUserRepository;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Intentionally public credentials for the disposable portfolio demo only. */
@Component
@Profile("demo")
public class DemoAccounts implements ApplicationRunner {
    public record DemoAccount(String username, String password, Role role) {}

    private static final List<DemoAccount> ACCOUNTS = List.of(
            new DemoAccount("demo-admin", "PolicyFlowAdmin!2026", Role.ADMIN),
            new DemoAccount("demo-viewer", "PolicyFlowViewer!2026", Role.VIEWER));

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    public DemoAccounts(AppUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (DemoAccount account : ACCOUNTS) {
            if (users.findByUsername(account.username()).isPresent()) {
                throw new IllegalStateException("Reserved demo username already exists: " + account.username());
            }
            users.save(new AppUser(account.username(), encoder.encode(account.password()), account.role()));
        }
    }

    public List<DemoAccount> accounts() {
        return ACCOUNTS;
    }
}
