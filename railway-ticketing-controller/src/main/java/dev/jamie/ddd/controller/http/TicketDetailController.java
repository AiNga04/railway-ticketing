package dev.jamie.ddd.controller.http;

import dev.jamie.ddd.application.service.ticket.TicketDetailAppService;
import dev.jamie.ddd.controller.model.enums.ResultCode;
import dev.jamie.ddd.controller.model.enums.ResultUtil;
import dev.jamie.ddd.controller.model.vo.ResultMessage;
import dev.jamie.ddd.controller.model.vo.TicketDetailVO;
import dev.jamie.ddd.domain.model.entity.TicketDetail;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets")
@Slf4j
@RequiredArgsConstructor
public class TicketDetailController {

    private final TicketDetailAppService ticketDetailAppService;

    /**
     * Lấy danh sách tất cả vé (có phân trang)
     * GET /api/v1/tickets?page=0&size=10
     */
    @GetMapping
    public ResponseEntity<ResultMessage<Page<TicketDetailVO>>> getAllTickets(
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        log.debug("Fetching all ticket details with pagination: {}", pageable);
        Page<TicketDetail> ticketDetailPage = ticketDetailAppService.getAllTickets(pageable);
        Page<TicketDetailVO> voPage = ticketDetailPage.map(TicketDetailVO::fromEntity);
        return ResultUtil.data(voPage);
    }

    /**
     * Lấy chi tiết vé theo ticketId (activityId) và detailId
     * GET /api/v1/tickets/{ticketId}/details/{detailId}
     */
    @GetMapping("/{ticketId}/details/{detailId}")
    public ResponseEntity<ResultMessage<TicketDetailVO>> getTicketDetail(
            @PathVariable("ticketId") Long ticketId,
            @PathVariable("detailId") Long detailId
    ) {
        log.debug("Fetching ticket detail - ticketId: {}, detailId: {}", ticketId, detailId);

        TicketDetail detail = ticketDetailAppService.getTicketDetailById(detailId);
        if (detail == null || !ticketId.equals(detail.getActivityId())) {
            return ResultUtil.error(ResultCode.NOT_FOUND, "Không tìm thấy hạng vé thuộc đợt mở bán này");
        }

        return ResultUtil.data(TicketDetailVO.fromEntity(detail));
    }
}
