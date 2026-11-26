package dev.jamie.ddd.infrastructure.persistence.repository;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import dev.jamie.ddd.domain.repository.TicketDetailRepository;
import dev.jamie.ddd.infrastructure.persistence.mapper.TicketDetailJPAMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Slf4j
@RequiredArgsConstructor
public class TicketDetailInfrasRepositoryImpl implements TicketDetailRepository {

    private final TicketDetailJPAMapper ticketDetailJPAMapper;

    @Override
    public Optional<TicketDetail> findById(Long id) {
        log.debug("Fetching TicketDetail from DB by id: {}", id);
        return ticketDetailJPAMapper.findById(id);
    }

    @Override
    public TicketDetail save(TicketDetail ticketDetail) {
        log.debug("Saving TicketDetail to DB: {}", ticketDetail.getId());
        return ticketDetailJPAMapper.save(ticketDetail);
    }

    @Override
    public boolean deductStockAtomic(Long id, int quantity) {
        int updatedRows = ticketDetailJPAMapper.deductStockAtomic(id, quantity);
        return updatedRows > 0;
    }

    @Override
    public Page<TicketDetail> search(Pageable pageable) {
        return ticketDetailJPAMapper.findAll(pageable);
    }
}