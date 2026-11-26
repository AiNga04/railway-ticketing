package dev.jamie.ddd.domain.repository;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

public interface TicketDetailRepository {

    Optional<TicketDetail> findById(Long id);

    TicketDetail save(TicketDetail ticketDetail);

    boolean deductStockAtomic(Long id, int quantity);

    Page<TicketDetail> search(Pageable pageable);
}