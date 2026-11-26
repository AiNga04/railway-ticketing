CREATE DATABASE IF NOT EXISTS `vetautet`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE `vetautet`;

-- 1. Bảng đợt mở bán vé (Campaign / Event đợt tàu Tết)
CREATE TABLE IF NOT EXISTS `ticket` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
    `name` VARCHAR(100) NOT NULL COMMENT 'Tên đợt mở bán (VD: Vé Tàu Tết Ất Tỵ 2025 - Đợt 1)',
    `description` TEXT COMMENT 'Mô tả chi tiết đợt mở bán',
    `start_time` DATETIME NOT NULL COMMENT 'Thời gian bắt đầu mở bán',
    `end_time` DATETIME NOT NULL COMMENT 'Thời gian kết thúc mở bán',
    `status` INT NOT NULL DEFAULT 1 COMMENT '0: INACTIVE, 1: ACTIVE, 2: DELETED',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Thời gian tạo',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Thời gian cập nhật cuối',
    PRIMARY KEY (`id`),
    KEY `idx_start_time` (`start_time`),
    KEY `idx_end_time` (`end_time`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'Bảng đợt mở bán vé tàu';

-- 2. Bảng chi tiết hạng vé / chặng tàu (Ticket Item)
CREATE TABLE IF NOT EXISTS `ticket_item` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT 'Primary key',
    `activity_id` BIGINT NOT NULL COMMENT 'FK tới bảng ticket (Đợt mở bán)',
    `name` VARCHAR(100) NOT NULL COMMENT 'Tên loại vé (VD: Tàu SE1 - Sài Gòn đi Hà Nội - Giường nằm khoang 4)',
    `description` TEXT COMMENT 'Thông tin toa, giờ tàu chạy, quy định hành lý',
    `stock_initial` INT NOT NULL DEFAULT 0 COMMENT 'Tổng số ghế/vé phát hành ban đầu',
    `stock_available` INT NOT NULL DEFAULT 0 COMMENT 'Số ghế/vé khả dụng hiện tại',
    `is_stock_prepared` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Đã warm-up tồn kho lên Redis chưa (0: Chưa, 1: Rồi)',
    `price_original` BIGINT NOT NULL COMMENT 'Giá vé gốc (VNĐ)',
    `price_flash` BIGINT NOT NULL COMMENT 'Giá vé ưu đãi / mở bán sớm (VNĐ)',
    `sale_start_time` DATETIME NOT NULL COMMENT 'Thời gian bắt đầu bán hạng vé này',
    `sale_end_time` DATETIME NOT NULL COMMENT 'Thời gian kết thúc bán hạng vé này',
    `status` INT NOT NULL DEFAULT 1 COMMENT '0: INACTIVE, 1: ACTIVE, 2: DELETED',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Thời gian tạo',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT 'Thời gian cập nhật cuối',
    PRIMARY KEY (`id`),
    KEY `idx_activity_id` (`activity_id`),
    KEY `idx_sale_start_time` (`sale_start_time`),
    KEY `idx_sale_end_time` (`sale_end_time`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'Bảng chi tiết hạng vé tàu';

-- MOCK DATA: Dữ liệu mẫu Vé Tàu Tết
INSERT INTO `ticket` (`id`, `name`, `description`, `start_time`, `end_time`, `status`)
VALUES
    (1, 'Mở Bán Vé Tàu Tết - Chiều Về (Sài Gòn -> Hà Nội)', 'Đợt mở bán cao điểm phục vụ hành khách về quê ăn Tết từ 20 đến 28 tháng Chạp', '2026-11-01 08:00:00', '2027-02-05 23:59:59', 1),
    (2, 'Mở Bán Vé Tàu Tết - Chiều Vào (Hà Nội -> Sài Gòn)', 'Đợt mở bán vé sau Tết từ mùng 4 đến mùng 15 tháng Giêng', '2026-11-15 08:00:00', '2027-02-25 23:59:59', 1);

INSERT INTO `ticket_item` (`activity_id`, `name`, `description`, `stock_initial`, `stock_available`, `is_stock_prepared`, `price_original`, `price_flash`, `sale_start_time`, `sale_end_time`, `status`)
VALUES
    (1, 'Tàu SE1 (SG - HN) - Ngồi mềm điều hòa', 'Toa 3, 4 - Khởi hành 22:00 tại Ga Sài Gòn', 500, 500, 0, 1450000, 1250000, '2026-11-01 08:00:00', '2027-02-05 23:59:59', 1),
    (1, 'Tàu SE1 (SG - HN) - Giường nằm khoang 4', 'Toa 8, 9 - Điều hòa 2 chiều, miễn phí nước suối', 200, 200, 0, 2350000, 2100000, '2026-11-01 08:00:00', '2027-02-05 23:59:59', 1),
    (2, 'Tàu SE2 (HN - SG) - Ngồi mềm điều hòa', 'Toa 2, 3 - Khởi hành 21:55 tại Ga Hà Nội', 600, 600, 0, 1450000, 1300000, '2026-11-15 08:00:00', '2027-02-25 23:59:59', 1),
    (2, 'Tàu SE2 (HN - SG) - Giường nằm khoang 6', 'Toa 6, 7 - Tầng 1 & Tầng 2', 300, 300, 0, 1980000, 1800000, '2026-11-15 08:00:00', '2027-02-25 23:59:59', 1);