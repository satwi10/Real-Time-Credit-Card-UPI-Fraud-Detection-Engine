package com.project087.fraud.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.project087.fraud.entity.SystemConfigEntity;
import com.project087.fraud.repository.SystemConfigRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

@Service
public class ConfigCacheService {

    private static final String PREFIX = "cfg:";
    private final SystemConfigRepository configRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public ConfigCacheService(SystemConfigRepository configRepository,
                              StringRedisTemplate redisTemplate,
                              ObjectMapper objectMapper) {
        this.configRepository = configRepository;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getConfig(String key, Map<String, Object> defaults) {
        try {
            String cached = redisTemplate.opsForValue().get(PREFIX + key);
            if (cached != null) {
                return objectMapper.readValue(cached, new TypeReference<>() {});
            }
        } catch (Exception ignored) {
            // Redis unavailable; fall back to PostgreSQL
        }

        Map<String, Object> value = configRepository.findById(key)
                .map(SystemConfigEntity::getConfigValue)
                .orElse(defaults);

        try {
            redisTemplate.opsForValue().set(PREFIX + key, objectMapper.writeValueAsString(value), Duration.ofMinutes(5));
        } catch (Exception ignored) {
            // Ignore cache write failures
        }
        return value;
    }

    public void evict(String key) {
        try {
            redisTemplate.delete(PREFIX + key);
        } catch (Exception ignored) {
        }
    }

    public static double asDouble(Map<String, Object> map, String key, double fallback) {
        Object val = map.get(key);
        return val instanceof Number n ? n.doubleValue() : fallback;
    }

    public static int asInt(Map<String, Object> map, String key, int fallback) {
        Object val = map.get(key);
        return val instanceof Number n ? n.intValue() : fallback;
    }
}
