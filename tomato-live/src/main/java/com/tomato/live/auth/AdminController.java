package com.tomato.live.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final JdbcTemplate db;
    public AdminController(JdbcTemplate db){this.db=db;}
    @GetMapping("/users") public List<Map<String,Object>> users(){return db.query("SELECT id,email,role,created_at FROM app_user ORDER BY created_at DESC LIMIT 500",(rs,n)->Map.of("id",rs.getObject("id",UUID.class),"email",rs.getString("email"),"role",rs.getString("role"),"createdAt",rs.getTimestamp("created_at").toInstant()));}
}
