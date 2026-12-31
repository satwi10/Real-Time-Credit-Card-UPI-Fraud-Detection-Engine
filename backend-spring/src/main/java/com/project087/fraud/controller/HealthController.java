package com.project087.fraud.controller;

import com.project087.fraud.service.MlClientService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class HealthController {

    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final MlClientService mlClientService;

    public HealthController(DataSource dataSource,
                            StringRedisTemplate redisTemplate,
                            MlClientService mlClientService) {
        this.dataSource = dataSource;
        this.redisTemplate = redisTemplate;
        this.mlClientService = mlClientService;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        String pgStatus = checkPostgres();
        String redisStatus = checkRedis();
        String mlStatus = mlClientService.isHealthy() ? "UP" : "DOWN";
        String overall = "UP".equals(pgStatus) ? "UP" : "DEGRADED";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", overall);
        body.put("api", "UP");
        body.put("postgres", pgStatus);
        body.put("redis", redisStatus);
        body.put("mlService", mlStatus);
        return ResponseEntity.ok(body);
    }

    private String checkPostgres() {
        try (Connection conn = dataSource.getConnection()) {
            return conn.isValid(1) ? "UP" : "DOWN";
        } catch (Exception e) {
            return "DOWN";
        }
    }

    private String checkRedis() {
        try {
            String pong = redisTemplate.getConnectionFactory().getConnection().ping();
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception e) {
            return "DOWN";
        }
    }
}
