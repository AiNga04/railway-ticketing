package dev.jamie.ddd.infrastructure.distributed.redisson.impl;

import dev.jamie.ddd.infrastructure.distributed.redisson.RedisDistributedLocker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Slf4j
@RequiredArgsConstructor
public class RedissonDistributedLocker implements RedisDistributedLocker {

    private final RLock rLock;
    private final String lockKey;

    @Override
    public boolean tryLock(long waitTime, long leaseTime, TimeUnit unit) throws InterruptedException {
        boolean acquired = rLock.tryLock(waitTime, leaseTime, unit);
        log.debug("Lock [{}] acquire with leaseTime result: {}", lockKey, acquired);
        return acquired;
    }

    @Override
    public boolean tryLock(long waitTime, TimeUnit unit) throws InterruptedException {
        // leaseTime = -1 kích hoạt Watchdog của Redisson
        boolean acquired = rLock.tryLock(waitTime, -1, unit);
        log.debug("Lock [{}] acquire with Watchdog result: {}", lockKey, acquired);
        return acquired;
    }

    @Override
    public void lock(long leaseTime, TimeUnit unit) {
        rLock.lock(leaseTime, unit);
    }

    @Override
    public void unlock() {
        try {
            if (isLocked() && isHeldByCurrentThread()) {
                rLock.unlock();
            }
        } catch (IllegalMonitorStateException e) {
            log.warn("Lock [{}] already released or expired before unlock", lockKey);
        }
    }

    @Override
    public boolean isLocked() {
        return rLock.isLocked();
    }

    @Override
    public boolean isHeldByThread(long threadId) {
        return rLock.isHeldByThread(threadId);
    }

    @Override
    public boolean isHeldByCurrentThread() {
        return rLock.isHeldByCurrentThread();
    }
}