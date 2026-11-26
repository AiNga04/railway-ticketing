package dev.jamie.ddd.infrastructure.persistence.mapper;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketDetailJPAMapper extends JpaRepository<TicketDetail, Long> {

    @Modifying
    @Query("""
            UPDATE TicketDetail t
            SET t.stockAvailable = t.stockAvailable - :quantity,
                t.updatedAt = CURRENT_TIMESTAMP
            WHERE t.id = :id
              AND t.status = dev.jamie.ddd.domain.model.enums.EN_Status.ACTIVE
              AND t.stockAvailable >= :quantity
            """)
    int deductStockAtomic(@Param("id") Long id, @Param("quantity") int quantity);
}