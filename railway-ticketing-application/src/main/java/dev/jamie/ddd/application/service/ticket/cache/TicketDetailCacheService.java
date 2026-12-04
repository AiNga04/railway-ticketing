package dev.jamie.ddd.application.service.ticket.cache;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import dev.jamie.ddd.domain.service.TicketDetailDomainService;
import dev.jamie.ddd.infrastructure.cache.local.LocalCacheService;
import dev.jamie.ddd.infrastructure.cache.redis.RedisInfrastructureService;
import dev.jamie.ddd.infrastructure.distributed.redisson.RedisDistributedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class TicketDetailCacheService {

    private static final String KEY_PREFIX = "PRO_TICKET:ITEM:";
    private static final String LOCK_PREFIX = "PRO_LOCK_KEY:ITEM:";
    private static final long REDIS_BASE_TTL_SECONDS = 300L;      // L2 sống 5 phút
    private static final long REDIS_NULL_TTL_SECONDS = 60L;       // L2 Null Marker sống 1 phút
    private static final Duration LOCAL_TTL = Duration.ofSeconds(30); // L1 sống 30 giây

    private final TicketDetailDomainService ticketDetailDomainService;
    private final RedisDistributedService redisDistributedService;
    private final RedisInfrastructureService redisInfrastructureService;
    private final LocalCacheService localCacheService;
    private final TicketListPageCache ticketListPageCache;

    public TicketDetail getTicketDetailVip(Long id, Long version) {
        String cacheKey = buildKey(id);

        // BƯỚC 1: Đọc L1 Local Cache (Tốc độ nanosecond, không tốn network I/O)
        TicketDetail localCached = localCacheService.get(cacheKey, TicketDetail.class);
        if (localCached != null) {
            return unwrapNullMarker(localCached);
        }

        // BƯỚC 2: L1 Miss -> Đọc L2 Distributed Redis Cache
        TicketDetail redisCached = redisInfrastructureService.getObject(cacheKey, TicketDetail.class);
        if (redisCached != null) {
            // Đồng bộ ngược lại lên L1 để các request sau không cần gọi Redis nữa
            localCacheService.put(cacheKey, redisCached, LOCAL_TTL);
            return unwrapNullMarker(redisCached);
        }

        // BƯỚC 3: L2 Miss -> Khóa phân tán chống Cache Breakdown (Stampede)
        String lockKey = LOCK_PREFIX + id;
        return redisDistributedService.executeWithLock(lockKey, 2, TimeUnit.SECONDS, () -> {
            // Double-Check L2 Redis sau khi giành được lock
            TicketDetail doubleChecked = redisInfrastructureService.getObject(cacheKey, TicketDetail.class);
            if (doubleChecked != null) {
                localCacheService.put(cacheKey, doubleChecked, LOCAL_TTL);
                return unwrapNullMarker(doubleChecked);
            }

            // BƯỚC 4: Truy vấn Database
            TicketDetail fromDb = ticketDetailDomainService.getTicketDetailById(id);
            log.debug("L1 & L2 Cache Miss -> Query DB ticketId={}, found={}", id, fromDb != null);

            if (fromDb == null) {
                TicketDetail nullMarker = new TicketDetail();
                redisInfrastructureService.put(cacheKey, nullMarker, REDIS_NULL_TTL_SECONDS, TimeUnit.SECONDS);
                localCacheService.put(cacheKey, nullMarker, LOCAL_TTL);
                return null;
            }

            // BƯỚC 5: Ghi vào cả L2 (kèm Random Jitter chống Avalanche) và L1
            long jitterTtl = REDIS_BASE_TTL_SECONDS + ThreadLocalRandom.current().nextLong(60);
            redisInfrastructureService.put(cacheKey, fromDb, jitterTtl, TimeUnit.SECONDS);
            localCacheService.put(cacheKey, fromDb, LOCAL_TTL);
            return fromDb;
        });
    }

    /**
     * Xóa đồng thời cả L1 Local và L2 Redis khi dữ liệu thay đổi
     */
    public void evictTicketCache(Long id) {
        String cacheKey = buildKey(id);
        localCacheService.evict(cacheKey);
        redisInfrastructureService.put(cacheKey, null, 1, TimeUnit.MILLISECONDS);
        ticketListPageCache.invalidateAll();
    }

    private TicketDetail unwrapNullMarker(TicketDetail detail) {
        return detail.getId() == null ? null : detail;
    }

    private String buildKey(Long itemId) {
        return KEY_PREFIX + itemId;
    }
}
