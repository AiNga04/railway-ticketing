package dev.jamie.ddd.controller.model.vo;

import dev.jamie.ddd.domain.model.entity.TicketDetail;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketDetailVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long activityId;
    private String name;
    private String description;
    private int stockInitial;
    private int stockAvailable;
    private boolean isStockPrepared;
    private Long priceOriginal;
    private Long priceFlash;
    private LocalDateTime saleStartTime;
    private LocalDateTime saleEndTime;
    private Integer status;

    public static TicketDetailVO fromEntity(TicketDetail entity) {
        if (entity == null) {
            return null;
        }
        return TicketDetailVO.builder()
                .id(entity.getId())
                .activityId(entity.getActivityId())
                .name(entity.getName())
                .description(entity.getDescription())
                .stockInitial(entity.getStockInitial())
                .stockAvailable(entity.getStockAvailable())
                .isStockPrepared(entity.isStockPrepared())
                .priceOriginal(entity.getPriceOriginal())
                .priceFlash(entity.getPriceFlash())
                .saleStartTime(entity.getSaleStartTime())
                .saleEndTime(entity.getSaleEndTime())
                .status(entity.getStatus() != null ? entity.getStatus().getCode() : null)
                .build();
    }
}
