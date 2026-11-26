package dev.jamie.ddd.controller.advice;

import dev.jamie.ddd.controller.model.enums.ResultCode;
import dev.jamie.ddd.controller.model.enums.ResultUtil;
import dev.jamie.ddd.controller.model.vo.ResultMessage;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    // 400: Lỗi validate @Valid hoặc sai kiểu tham số URL
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ResultMessage<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return ResultUtil.error(ResultCode.BAD_REQUEST, details);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    public ResponseEntity<ResultMessage<Void>> handleBadRequest(Exception ex) {
        return ResultUtil.error(ResultCode.BAD_REQUEST, ex.getMessage());
    }

    // 404: Sai đường dẫn API (Spring Boot 3.2+ / 4.x ném NoResourceFoundException)
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ResultMessage<Void>> handleNotFound(NoResourceFoundException ex) {
        return ResultUtil.error(ResultCode.NOT_FOUND);
    }

    // 409: Xung đột nghiệp vụ (Hết ghế, tranh chấp Distributed Lock)
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ResultMessage<Void>> handleConflict(IllegalStateException ex) {
        return ResultUtil.error(ResultCode.CONFLICT, ex.getMessage());
    }

    // 429: Vượt ngưỡng RateLimiter hoặc Bulkhead của Resilience4j
    @ExceptionHandler({RequestNotPermitted.class, BulkheadFullException.class})
    public ResponseEntity<ResultMessage<Void>> handleTooManyRequests(Exception ex) {
        log.warn("Resilience4j rate/bulkhead limit exceeded: {}", ex.getMessage());
        return ResultUtil.error(ResultCode.TOO_MANY_REQUESTS);
    }

    // 503: CircuitBreaker đang mở (OPEN)
    @ExceptionHandler(CallNotPermittedException.class)
    public ResponseEntity<ResultMessage<Void>> handleServiceUnavailable(CallNotPermittedException ex) {
        log.warn("Resilience4j circuit breaker is OPEN: {}", ex.getMessage());
        return ResultUtil.error(ResultCode.SERVICE_UNAVAILABLE);
    }

    // 500: Các lỗi hệ thống không mong muốn khác
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ResultMessage<Void>> handleGeneralException(Exception ex) {
        log.error("Unhandled system exception: ", ex);
        return ResultUtil.error(ResultCode.INTERNAL_SERVER_ERROR);
    }
}
