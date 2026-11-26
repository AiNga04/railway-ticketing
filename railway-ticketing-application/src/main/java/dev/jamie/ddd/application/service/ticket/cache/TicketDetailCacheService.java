package dev.jamie.ddd.application.service.ticket.cache;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import dev.jamie.ddd.domain.service.TicketDetailDomainService;
import dev.jamie.ddd.infrastructure.cache.redis.RedisInfrastructureService;
import dev.jamie.ddd.infrastructure.distributed.redisson.RedisDistributedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@RequiredArgsConstructor
public class TicketDetailCacheService {

    private static final String KEY_PREFIX = "PRO_TICKET:ITEM:";
    private static final String LOCK_PREFIX = "PRO_LOCK_KEY:ITEM:";
    private static final long BASE_TTL_SECONDS = 300L;      // Cache sống 5 phút
    private static final long NULL_CACHE_TTL_SECONDS = 60L; // Cache giá trị rỗng 1 phút chống Penetration

    private final TicketDetailDomainService ticketDetailDomainService;
    private final RedisDistributedService redisDistributedService;
    private final RedisInfrastructureService redisInfrastructureService;

    /**
     * Phiên bản chuẩn Production: Chống Cache Breakdown (Distributed Lock),
     * Cache Penetration (Null Object Marker) và Cache Avalanche (Random Jitter TTL).
     */
    public TicketDetail getTicketDetailVip(Long id, Long version) {
        String cacheKey = genEventItemKey(id);

        // 1. Đọc từ Redis Cache trước
        TicketDetail cached = redisInfrastructureService.getObject(cacheKey, TicketDetail.class);
        if (cached != null) {
            // Nếu là bản ghi rỗng đánh dấu không tồn tại (id == null) -> trả về null ngay, không chạm DB
            return isNullMarker(cached) ? null : cached;
        }

        // 2. Cache Miss -> Dùng executeWithLock (đã tích hợp sẵn Watchdog + finally unlock an toàn)
        String lockKey = LOCK_PREFIX + id;
        return redisDistributedService.executeWithLock(lockKey, 2, TimeUnit.SECONDS, () -> {
            // 3. Double-Check Cache sau khi giành được khóa (tránh 1000 thread xếp hàng gọi DB lặp lại)
            TicketDetail doubleChecked = redisInfrastructureService.getObject(cacheKey, TicketDetail.class);
            if (doubleChecked != null) {
                return isNullMarker(doubleChecked) ? null : doubleChecked;
            }

            // 4. Vẫn chưa có trong Cache -> Truy vấn xuống Database
            TicketDetail fromDb = ticketDetailDomainService.getTicketDetailById(id);
            log.debug("Cache miss -> Query DB for ticketId={}, version={}, found={}", id, version, fromDb != null);

            if (fromDb == null) {
                // Lưu Null Marker (TicketDetail rỗng với id = null) trong 60s để chặn tấn công ID rác
                redisInfrastructureService.put(cacheKey, new TicketDetail(), NULL_CACHE_TTL_SECONDS, TimeUnit.SECONDS);
                return null;
            }

            // 5. Lưu vào Redis kèm TTL ngẫu nhiên (300s + 0~60s) để tránh hết hạn đồng loạt (Avalanche)
            long jitterTtl = BASE_TTL_SECONDS + ThreadLocalRandom.current().nextLong(60);
            redisInfrastructureService.put(cacheKey, fromDb, jitterTtl, TimeUnit.SECONDS);
            return fromDb;
        });
    }

    /**
     * Xóa cache khi Admin cập nhật giá vé hoặc thông tin chuyến tàu (Cache-Aside Invalidation)
     */
    public void evictTicketCache(Long id) {
        redisInfrastructureService.put(genEventItemKey(id), null, 1, TimeUnit.MILLISECONDS);
    }

    private boolean isNullMarker(TicketDetail detail) {
        return detail.getId() == null;
    }

    private String genEventItemKey(Long itemId) {
        return KEY_PREFIX + itemId;
    }
}