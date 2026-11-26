package dev.jamie.ddd.infrastructure.distributed.redisson;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public interface RedisDistributedService {

    RedisDistributedLocker getDistributedLock(String lockKey);

    /**
     * Thực thi tác vụ an toàn bên trong Distributed Lock, tự động unlock trong finally.
     */
    <T> T executeWithLock(String lockKey, long waitTime, TimeUnit unit, Supplier<T> task);
}