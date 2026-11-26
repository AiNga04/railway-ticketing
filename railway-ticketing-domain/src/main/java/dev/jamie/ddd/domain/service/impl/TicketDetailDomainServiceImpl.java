package dev.jamie.ddd.domain.service.impl;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import dev.jamie.ddd.domain.repository.TicketDetailRepository;
import dev.jamie.ddd.domain.service.TicketDetailDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class TicketDetailDomainServiceImpl implements TicketDetailDomainService {
    private final TicketDetailRepository ticketDetailRepository;

    @Override
    public TicketDetail getTicketDetailById(Long id) {
        return ticketDetailRepository.findById(id).orElse(null);
    }

    @Override
    public Page<TicketDetail> getTicketDetailByPage(Pageable pageable) {
        return ticketDetailRepository.search(pageable);
    }
}
