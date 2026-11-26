package dev.jamie.ddd.controller.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ResultCode {

    // 2xx: Success
    SUCCESS(HttpStatus.OK, "Thành công"),
    CREATED(HttpStatus.CREATED, "Tạo tài nguyên thành công"),

    // 4xx: Client & Business Rule Errors
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Yêu cầu hoặc tham số không hợp lệ"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Chưa xác thực hoặc phiên đăng nhập đã hết hạn"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập tài nguyên này"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu vé hoặc chuyến tàu yêu cầu"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Phương thức HTTP không được hỗ trợ"),
    CONFLICT(HttpStatus.CONFLICT, "Xung đột dữ liệu: Hết vé hoặc ghế đang được người khác giữ chỗ"),
    UNPROCESSABLE_ENTITY(HttpStatus.UNPROCESSABLE_ENTITY, "Dữ liệu không thỏa mãn quy tắc nghiệp vụ"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Thao tác quá nhanh, vui lòng thử lại sau giây lát"),

    // 5xx: Server & Resilience4j Errors
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống nội bộ, vui lòng thử lại sau"),
    BAD_GATEWAY(HttpStatus.BAD_GATEWAY, "Lỗi kết nối tới dịch vụ đối tác (Cổng thanh toán)"),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Hệ thống đang bảo trì hoặc quá tải tạm thời"),
    GATEWAY_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Hết thời gian chờ phản hồi từ dịch vụ liên kết");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    public int code() {
        return this.httpStatus.value();
    }

    public String message() {
        return this.defaultMessage;
    }
}
