package dev.jamie.ddd.application.service.ticket.cache;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.jamie.ddd.domain.model.entity.TicketDetail;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Short-lived cache for the public ticket-list endpoint. Booking operations must
 * still validate inventory against the database.
 */
@Service
public class TicketListPageCache {

    private final Cache<PageKey, Page<TicketDetail>> pages = CacheBuilder.newBuilder()
            .maximumSize(256)
            .expireAfterWrite(1, TimeUnit.SECONDS)
            .build();

    public Page<TicketDetail> get(Pageable pageable, Supplier<Page<TicketDetail>> loader) {
        PageKey key = new PageKey(pageable.getOffset(), pageable.getPageSize(), pageable.getSort().toString());
        try {
            // Cache.get coalesces concurrent misses for the same page into one DB query.
            return pages.get(key, loader::get);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("Failed to load ticket list page", cause);
        }
    }

    public void invalidateAll() {
        pages.invalidateAll();
    }

    private record PageKey(long offset, int pageSize, String sort) {
    }
}
