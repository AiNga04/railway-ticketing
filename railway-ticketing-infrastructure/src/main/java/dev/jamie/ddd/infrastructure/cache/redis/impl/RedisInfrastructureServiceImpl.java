package dev.jamie.ddd.infrastructure.cache.redis.impl;

import dev.jamie.ddd.infrastructure.cache.redis.RedisInfrastructureService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class RedisInfrastructureServiceImpl implements RedisInfrastructureService {

    @Resource
    private RedisTemplate<Object, Object> redisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public void setString(String key, String value) {
        if (!StringUtils.hasLength(key)) {
            return;
        }
        redisTemplate.opsForValue().set(key, value);
    }

    @Override
    public String getString(String key) {
        if (!StringUtils.hasLength(key)) {
            return null;
        }
        return Optional.ofNullable(redisTemplate.opsForValue().get(key))
                .map(String::valueOf)
                .orElse(null);
    }

    @Override
    public void setObject(String key, Object value) {
        if (!StringUtils.hasLength(key)) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value);
        } catch (Exception e) {
            log.error("setObject error for key [{}]: {}", key, e.getMessage());
        }
    }

    @Override
    public <T> T getObject(String key, Class<T> targetClass) {
        if (!StringUtils.hasLength(key)) {
            return null;
        }
        Object result = redisTemplate.opsForValue().get(key);
        if (result == null) {
            return null;
        }

        try {
            if (targetClass.isInstance(result)) {
                return targetClass.cast(result);
            }
            if (result instanceof Map<?, ?>) {
                return objectMapper.convertValue(result, targetClass);
            }
            if (result instanceof String jsonStr) {
                return objectMapper.readValue(jsonStr, targetClass);
            }
        } catch (Exception e) {
            log.error("getObject deserialize error for key [{}]: {}", key, e.getMessage());
        }
        return null;
    }

    @Override
    public void put(String key, Object value, long timeout, TimeUnit unit) {
        if (!StringUtils.hasLength(key)) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key, value, timeout, unit);
        } catch (Exception e) {
            log.error("put cache with TTL error for key [{}]: {}", key, e.getMessage());
        }
    }

    @Override
    public void put(String key, Object value, long expireTime) {
        put(key, value, expireTime, TimeUnit.SECONDS);
    }
}