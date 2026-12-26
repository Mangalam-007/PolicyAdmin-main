package com.profilenexus.controller;

import com.profilenexus.config.DemoAccounts;
import com.profilenexus.dto.RegistrationRequest;
import com.profilenexus.service.RegistrationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final RegistrationService registrationService;

    private final Optional<DemoAccounts> demoAccounts;

    public AuthController(RegistrationService registrationService, Optional<DemoAccounts> demoAccounts) {
        this.demoAccounts = demoAccounts;
        this.registrationService = registrationService;
    }

    @GetMapping("/demo-accounts")
    public ResponseEntity<List<DemoAccounts.DemoAccount>> demoAccounts() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(demoAccounts.map(DemoAccounts::accounts).orElseGet(List::of));
    }

    @PostMapping("/register")
    public ResponseEntity<RegistrationService.RegisteredUser> register(
            @Valid @RequestBody RegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(registrationService.register(request));
    }

    public record CsrfResponse(String headerName, String parameterName, String token) {}

    public record CurrentUserResponse(String username, List<String> authorities) {}

    @GetMapping("/csrf")
    public ResponseEntity<CsrfResponse> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new CsrfResponse(
                csrfToken.getHeaderName(), csrfToken.getParameterName(), csrfToken.getToken()));
    }

    @GetMapping("/me")
    public ResponseEntity<CurrentUserResponse> currentUser(Authentication authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new CurrentUserResponse(
                authentication.getName(), authentication.getAuthorities().stream()
                        .map(authority -> authority.getAuthority()).toList()));
    }
}
