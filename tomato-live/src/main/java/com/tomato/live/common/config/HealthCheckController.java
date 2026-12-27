
package com.tomato.live.common.config;

import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthCheckController {

    private final JdbcTemplate jdbcTemplate;
    private final RedisConnectionFactory redisConnectionFactory;

    public HealthCheckController(
            JdbcTemplate jdbcTemplate,
            RedisConnectionFactory redisConnectionFactory) {

        this.jdbcTemplate = jdbcTemplate;
        this.redisConnectionFactory = redisConnectionFactory;
    }

    @GetMapping("/api/health-check")
    public Map<String, String> checkConnections() {

        String postgres = jdbcTemplate.queryForObject(
                "SELECT 'CONNECTED'",
                String.class
        );

        String redis;

        try (RedisConnection connection =
                     redisConnectionFactory.getConnection()) {

            redis = connection.ping();
        }

        return Map.of(
                "postgresql", postgres,
                "redis", redis
        );
    }
}
