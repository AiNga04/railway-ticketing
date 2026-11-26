package dev.jamie.ddd.controller.model.enums;

import dev.jamie.ddd.controller.model.vo.ResultMessage;
import org.springframework.http.ResponseEntity;

public final class ResultUtil {

    private ResultUtil() {
    }

    public static <T> ResponseEntity<ResultMessage<T>> success() {
        return success(null);
    }

    public static <T> ResponseEntity<ResultMessage<T>> success(T data) {
        return data(data);
    }

    public static <T> ResponseEntity<ResultMessage<T>> data(T data) {
        ResultMessage<T> body = ResultMessage.<T>builder()
                .success(true)
                .code(ResultCode.SUCCESS.code())
                .message(ResultCode.SUCCESS.message())
                .result(data)
                .build();
        return ResponseEntity.status(ResultCode.SUCCESS.getHttpStatus()).body(body);
    }

    public static <T> ResponseEntity<ResultMessage<T>> error(ResultCode resultCode) {
        return error(resultCode, resultCode.message());
    }

    public static <T> ResponseEntity<ResultMessage<T>> error(ResultCode resultCode, String customMessage) {
        ResultMessage<T> body = ResultMessage.<T>builder()
                .success(false)
                .code(resultCode.code())
                .message(customMessage)
                .build();
        return ResponseEntity.status(resultCode.getHttpStatus()).body(body);
    }
}
