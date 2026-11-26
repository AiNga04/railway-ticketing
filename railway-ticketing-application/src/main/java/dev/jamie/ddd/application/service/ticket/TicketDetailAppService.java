package dev.jamie.ddd.application.service.ticket;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TicketDetailAppService {
    TicketDetail getTicketDetailById(Long id);

    Page<TicketDetail> getAllTickets(Pageable pageable);
}
