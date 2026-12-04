package dev.jamie.ddd.infrastructure.cache.local;

import java.time.Duration;

public interface LocalCacheService {
    <T> T get(String key, Class<T> targetClass);
    void put(String key, Object value, Duration timeout);
    void evict(String key);
    void clearAll();
    String getStatsSummary();
}
