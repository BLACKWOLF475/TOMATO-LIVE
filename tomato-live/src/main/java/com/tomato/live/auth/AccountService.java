package com.tomato.live.auth;

import com.tomato.live.security.JwtTokens;
import com.tomato.live.common.config.AuthenticationFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class AccountService {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private final JwtTokens tokens;

    public AccountService(JdbcTemplate db, PasswordEncoder passwords, JwtTokens tokens) {
        this.db = db; this.passwords = passwords; this.tokens = tokens;
    }

    @Transactional
    public AuthResult register(String email, String password, String role) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        String normalizedRole = role.trim().toUpperCase(Locale.ROOT);
        if (!normalizedRole.matches("CUSTOMER|RESTAURANT|RIDER")) throw new IllegalArgumentException("Role must be CUSTOMER, RESTAURANT, or RIDER");
        if (password.length() < 10) throw new IllegalArgumentException("Password must be at least 10 characters");
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO app_user(id,email,password_hash,role) VALUES (?,?,?,?)", id, normalized, passwords.encode(password), normalizedRole);
        if (normalizedRole.equals("RIDER")) db.update("INSERT INTO rider(id,user_id) VALUES (?,?)", UUID.randomUUID(), id);
        return new AuthResult(tokens.issue(id, normalizedRole), id, normalized, normalizedRole);
    }

    public AuthResult login(String email, String password) {
        var rows = db.query("SELECT id,email,password_hash,role FROM app_user WHERE email=?", (rs, n) -> new LoginRow(
                rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("password_hash"), rs.getString("role")),
                email.trim().toLowerCase(Locale.ROOT));
        if (rows.isEmpty() || !passwords.matches(password, rows.getFirst().hash())) throw new AuthenticationFailureException();
        var u = rows.getFirst();
        return new AuthResult(tokens.issue(u.id(), u.role()), u.id(), u.email(), u.role());
    }

    private record LoginRow(UUID id, String email, String hash, String role) { }
    public record AuthResult(String token, UUID userId, String email, String role) { }
}
