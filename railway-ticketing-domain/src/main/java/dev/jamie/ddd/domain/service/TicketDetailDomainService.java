package dev.jamie.ddd.domain.service;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TicketDetailDomainService {
    TicketDetail getTicketDetailById(Long id);
    Page<TicketDetail> getTicketDetailByPage(Pageable pageable);
}
