package dev.jamie.ddd.infrastructure.distributed.redisson;

import java.util.concurrent.TimeUnit;

public interface RedisDistributedLocker {

    /**
     * Thử lấy khóa có giới hạn thời gian giữ khóa cố định (tắt Watchdog).
     */
    boolean tryLock(long waitTime, long leaseTime, TimeUnit unit) throws InterruptedException;

    /**
     * Thử lấy khóa và kích hoạt cơ chế Watchdog tự động gia hạn (khuyên dùng cho nghiệp vụ DB).
     */
    boolean tryLock(long waitTime, TimeUnit unit) throws InterruptedException;

    /**
     * Chờ vô hạn tới khi lấy được khóa với thời gian giữ cố định.
     */
    void lock(long leaseTime, TimeUnit unit);

    /**
     * Giải phóng khóa an toàn (chỉ nhả nếu khóa thuộc về thread hiện tại).
     */
    void unlock();

    boolean isLocked();

    boolean isHeldByThread(long threadId);

    boolean isHeldByCurrentThread();
}