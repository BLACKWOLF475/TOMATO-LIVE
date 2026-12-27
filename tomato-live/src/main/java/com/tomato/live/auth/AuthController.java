package com.tomato.live.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AccountService accounts;
    public AuthController(AccountService accounts) { this.accounts = accounts; }
    @PostMapping("/register") public AccountService.AuthResult register(@Valid @RequestBody RegisterRequest r) { return accounts.register(r.email(), r.password(), r.role()); }
    @PostMapping("/login") public AccountService.AuthResult login(@Valid @RequestBody LoginRequest r) { return accounts.login(r.email(), r.password()); }

    public record RegisterRequest(@Email @NotBlank String email, @NotBlank @Size(min=10,max=100) String password, @NotBlank String role) { }
    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) { }
}
