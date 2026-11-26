package dev.jamie.ddd.infrastructure.distributed.redisson.impl;

import dev.jamie.ddd.infrastructure.distributed.redisson.RedisDistributedLocker;
import dev.jamie.ddd.infrastructure.distributed.redisson.RedisDistributedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
@Slf4j
@RequiredArgsConstructor
public class RedisDistributedServiceImpl implements RedisDistributedService {

    private final RedissonClient redissonClient;

    @Override
    public RedisDistributedLocker getDistributedLock(String lockKey) {
        return new RedissonDistributedLockerImpl(redissonClient.getLock(lockKey), lockKey);
    }

    @Override
    public <T> T executeWithLock(String lockKey, long waitTime, TimeUnit unit, Supplier<T> task) {
        RedisDistributedLocker locker = getDistributedLock(lockKey);
        boolean acquired = false;
        try {
            acquired = locker.tryLock(waitTime, unit);
            if (!acquired) {
                throw new IllegalStateException("Hệ thống đang xử lý giao dịch cho đối tượng này, vui lòng thử lại!");
            }
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Tiến trình chờ khóa bị gián đoạn", e);
        } finally {
            if (acquired) {
                locker.unlock();
            }
        }
    }
}