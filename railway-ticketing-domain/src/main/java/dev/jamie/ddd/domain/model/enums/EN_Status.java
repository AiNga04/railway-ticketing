package dev.jamie.ddd.domain.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

@Getter
@RequiredArgsConstructor
public enum EN_Status {
    INACTIVE(0, "Ngừng hoạt động / Chưa kích hoạt"),
    ACTIVE(1, "Đang hoạt động"),
    DELETED(2, "Đã xóa mềm (Soft Delete)");

    private final int code;
    private final String description;

    public static EN_Status fromCode(int code) {
        return Arrays.stream(values())
                .filter(status -> status.code == code)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Invalid EN_Status code: " + code));
    }
}