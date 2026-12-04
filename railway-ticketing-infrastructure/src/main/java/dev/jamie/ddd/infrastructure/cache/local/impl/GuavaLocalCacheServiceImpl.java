package dev.jamie.ddd.infrastructure.cache.local.impl;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheStats;
import dev.jamie.ddd.infrastructure.cache.local.LocalCacheService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class GuavaLocalCacheServiceImpl implements LocalCacheService {

    private static final int CONCURRENCY_LEVEL = 16;
    private static final int INITIAL_CAPACITY = 256;
    private static final long MAXIMUM_SIZE = 10_000L; // Chống OOM tuyệt đối
    private static final long DEFAULT_EXPIRE_SECONDS = 30L; // L1 TTL ngắn (30s) để tránh Stale Data

    private final Cache<String, Object> localCache;

    public GuavaLocalCacheServiceImpl() {
        this.localCache = CacheBuilder.newBuilder()
                .initialCapacity(INITIAL_CAPACITY)
                .maximumSize(MAXIMUM_SIZE)
                .concurrencyLevel(CONCURRENCY_LEVEL)
                .expireAfterWrite(DEFAULT_EXPIRE_SECONDS, TimeUnit.SECONDS)
                .recordStats() // Bật đo lường Hit/Miss cho Benchmark
                .build();
    }

    @Override
    public <T> T get(String key, Class<T> targetClass) {
        if (!StringUtils.hasLength(key)) {
            return null;
        }
        Object value = localCache.getIfPresent(key);
        if (value == null) {
            return null;
        }
        return targetClass.isInstance(value) ? targetClass.cast(value) : null;
    }

    @Override
    public void put(String key, Object value, Duration ttl) {
        if (!StringUtils.hasLength(key) || value == null) {
            return;
        }
        // Guava CacheBuilder cố định expireAfterWrite toàn cục;
        // nếu cần TTL động theo từng key thì chuyển sang Caffeine (expireAfter).
        localCache.put(key, value);
    }

    @Override
    public void evict(String key) {
        if (StringUtils.hasLength(key)) {
            localCache.invalidate(key);
        }
    }

    @Override
    public void clearAll() {
        localCache.invalidateAll();
    }

    @Override
    public String getStatsSummary() {
        CacheStats stats = localCache.stats();
        return String.format("L1 Guava Stats -> HitRate: %.2f%%, Hits: %d, Misses: %d, Evictions: %d",
                stats.hitRate() * 100, stats.hitCount(), stats.missCount(), stats.evictionCount());
    }
}