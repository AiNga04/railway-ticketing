package dev.jamie.ddd.application.service.ticket.impl;

import dev.jamie.ddd.application.service.ticket.TicketDetailAppService;
import dev.jamie.ddd.application.service.ticket.cache.TicketDetailCacheService;
import dev.jamie.ddd.application.service.ticket.cache.TicketListPageCache;
import dev.jamie.ddd.domain.model.entity.TicketDetail;
import dev.jamie.ddd.domain.service.TicketDetailDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class TicketDetailAppServiceImpl implements TicketDetailAppService {

    private final TicketDetailCacheService ticketDetailCacheService;
    private final TicketListPageCache ticketListPageCache;
    private final TicketDetailDomainService ticketDetailDomainService;

    @Override
    public TicketDetail getTicketDetailById(Long id) {
        return ticketDetailCacheService.getTicketDetailVip(id, 1L);
    }

    @Override
    public Page<TicketDetail> getAllTickets(Pageable pageable) {
        return ticketListPageCache.get(pageable, () -> ticketDetailDomainService.getTicketDetailByPage(pageable));
    }
}
