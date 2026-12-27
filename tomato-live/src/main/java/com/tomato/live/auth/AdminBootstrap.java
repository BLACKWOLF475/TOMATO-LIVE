package com.tomato.live.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final JdbcTemplate db; private final PasswordEncoder encoder; private final boolean enabled; private final String email; private final String password;
    public AdminBootstrap(JdbcTemplate db,PasswordEncoder encoder,@Value("${tomato.admin-bootstrap-enabled:false}") boolean enabled,
                          @Value("${tomato.admin-bootstrap-email:}") String email,@Value("${tomato.admin-bootstrap-password:}") String password){this.db=db;this.encoder=encoder;this.enabled=enabled;this.email=email;this.password=password;}
    @Override public void run(ApplicationArguments args){if(!enabled)return;if(email.isBlank()||password.length()<16)throw new IllegalStateException("Admin bootstrap requires an email and a password of at least 16 characters");Integer count=db.queryForObject("SELECT count(*) FROM app_user WHERE email=?",Integer.class,email.trim().toLowerCase());if(count==0)db.update("INSERT INTO app_user(id,email,password_hash,role) VALUES (?,?,?,'ADMIN')",UUID.randomUUID(),email.trim().toLowerCase(),encoder.encode(password));}
}
