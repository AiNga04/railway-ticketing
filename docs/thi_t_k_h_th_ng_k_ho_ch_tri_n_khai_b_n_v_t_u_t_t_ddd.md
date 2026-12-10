# Thiết kế Kiến trúc, Database, API & Kế hoạch Triển khai Hệ thống Bán Vé Tàu Tết (Enterprise DDD)

---

## 1. Chuẩn hóa Kiến trúc theo Codebase hiện tại (OOP, SOLID & Pragmatic DDD)

Từ 4 class nền tảng đã xây dựng (`BaseEntity`, `EN_Status`, `ResultMessage<T>`, `ResultUtil`), hệ thống đi theo hướng **Pragmatic DDD (DDD thực dụng)** — các Domain Entity kế thừa trực tiếp `BaseEntity` (dùng JPA `@MappedSuperclass` để quản lý vòng đời bản ghi và Soft Delete qua `EN_Status`), giúp giảm bớt lớp mapping trung gian dư thừa nhưng vẫn giữ trọn vẹn tính đóng gói nghiệp vụ bên trong Entity.

### Phân rã 5 Bounded Context
1. **Identity & Access (`iam`):** Quản lý tài khoản, xác thực JWT, phân quyền RBAC (`ROLE_PASSENGER`, `ROLE_STATION_STAFF`, `ROLE_ADMIN`) và định danh hành khách chính chủ.
2. **Train & Schedule (`schedule`):** Quản lý danh mục ga, đoàn tàu, lịch trình chuyến tàu theo ngày, thứ tự các ga dừng và cấu hình toa/ghế vật lý.
3. **Inventory & Reservation (`inventory`):** Trái tim chịu tải cao của hệ thống. Quản lý tồn kho ghế **theo chặng ga (Segment-based)**, giữ chỗ tạm thời 10 phút qua Redis TTL và khóa phân tán Redisson.
4. **Booking & Ticketing (`booking`):** Quản lý đơn đặt vé, áp dụng quy tắc chống đầu cơ vé Tết (giới hạn số vé/CCCD), tính chiết khấu đối tượng (Trẻ em, Sinh viên, Người cao tuổi), phát hành vé điện tử (QR) và xử lý hủy/hoàn vé.
5. **Payment (`payment`):** Tích hợp cổng thanh toán (VNPay/MoMo), đảm bảo tính lũy đẳng (Idempotency) khi nhận Webhook/IPN và đối soát giao dịch hoàn tiền.

### 4 Nguyên tắc Thiết kế Cốt lõi (OOP & SOLID)
* **Tách bạch Trạng thái Kỹ thuật (`EN_Status`) và Trạng thái Nghiệp vụ (SRP):** `BaseEntity` đã chiếm cột `status` (`0: INACTIVE`, `1: ACTIVE`, `2: DELETED`) để phục vụ bật/tắt dữ liệu và xóa mềm. Do đó, mọi trạng thái vòng đời nghiệp vụ phải dùng cột riêng (`sale_status`, `allocation_status`, `order_status`, `ticket_status`, `payment_status`) thay vì dùng chung cột `status`.
* **Rich Domain Model thay vì Anemic Model (OOP Encapsulation):** Các Entity như `SeatAllocation`, `BookingOrder`, `Ticket` không dùng `@Setter` tràn lan cho các trường trạng thái. Mọi thay đổi trạng thái phải đi qua phương thức nghiệp vụ (`hold()`, `confirmSold()`, `release()`, `cancel()`) để tự kiểm tra tính bất biến (Invariant).
* **Mở rộng quy tắc vé Tết không cần sửa code lõi (OCP — Strategy Pattern):**
  * `PassengerDiscountStrategy`: Tách riêng công thức giảm giá cho từng đối tượng (`ADULT`, `ELDERLY`, `STUDENT`, `CHILD`). Khi bổ sung đối tượng ưu tiên mới, chỉ cần thêm 1 implementation mà không sửa `OrderAppService`.
  * `RefundFeePolicy`: Đóng gói quy tắc tính phí hoàn/hủy vé theo mốc giờ trước khi tàu chạy ($\ge 24\text{h}$ phạt 10%, $4\text{h}–24\text{h}$ phạt 20%, $< 4\text{h}$ từ chối hủy).
  * `PaymentGatewayStrategy`: Trừu tượng hóa cổng thanh toán (`VNPAY`, `MOMO`) để dễ dàng tích hợp thêm cổng mới.
* **Đảo ngược phụ thuộc (DIP):** Tầng `domain/repository` chỉ khai báo Interface thuần nghiệp vụ; tầng `infrastructure/persistence` chịu trách nhiệm implement bằng Spring Data JPA / MyBatis.

---

## 2. Sơ đồ ERD & Thiết kế Database Schema (`vetautet_enterprise.sql`)

### Nguyên tắc xử lý nghiệp vụ Đường sắt
* **Bài toán trùng chặng (Segment Overlapping):** Một chuyến tàu `SE2` chạy qua các ga theo thứ tự `stop_order`: `1 (Sài Gòn) -> 2 (Nha Trang) -> 3 (Quảng Ngãi) -> 4 (Đà Nẵng) -> 5 (Vinh) -> 6 (Hà Nội)`. Nếu ghế `01` đã được đặt từ ga `1 -> 3`, ghế đó vẫn **trống** cho khách đặt từ ga `3 -> 6`. Công thức kiểm tra xung đột hai khoảng $[A_{from}, A_{to})$ và $[B_{from}, B_{to})$ là:
  $$\text{Conflict} \iff A_{from} < B_{to} \land B_{from} < A_{to}$$
* **Chống Race Condition ở tầng DB:** Bảng `seat_allocation` và `booking_order` bắt buộc có cột `version` (`@Version` của JPA) làm chốt chặn Optimistic Lock cuối cùng sau lớp khóa Redisson.
* **Đồng bộ `BaseEntity`:** Mọi bảng chính đều có đầy đủ 3 cột của `BaseEntity` (`status TINYINT NOT NULL DEFAULT 1`, `created_at DATETIME(3)`, `updated_at DATETIME(3)`).

### Sơ đồ ERD Tổng thể

```mermaid
erDiagram
    SYS_USER ||--o{ SYS_USER_ROLE : has
    SYS_ROLE ||--o{ SYS_USER_ROLE : assigned_to
    SYS_USER ||--o{ BOOKING_ORDER : places

    TRAIN ||--o{ TRAIN_TRIP : operates
    TRAIN ||--o{ COACH : consists_of
    COACH ||--o{ SEAT : contains

    STATION ||--o{ TRIP_STOP : stops_at
    TRAIN_TRIP ||--o{ TRIP_STOP : defines_route
    TRAIN_TRIP ||--o{ SEAT_ALLOCATION : tracks_inventory
    SEAT ||--o{ SEAT_ALLOCATION : allocated_in

    BOOKING_ORDER ||--|{ TICKET : issues
    SEAT ||--o{ TICKET : assigned_to
    TRAIN_TRIP ||--o{ TICKET : booked_for
    TICKET ||--o| TICKET_REFUND : may_have

    BOOKING_ORDER ||--o{ PAYMENT_TRANSACTION : paid_via

    SYS_USER {
        bigint id PK
        varchar email UK
        varchar phone UK
        varchar password_hash
        varchar full_name
        varchar identity_number UK
        varchar account_state
        tinyint status
    }

    TRAIN {
        bigint id PK
        varchar train_code UK
        varchar train_type
        tinyint status
    }

    STATION {
        bigint id PK
        varchar station_code UK
        varchar station_name
        varchar city
        int km_from_hanoi
        tinyint status
    }

    TRAIN_TRIP {
        bigint id PK
        bigint train_id FK
        varchar trip_code UK
        date departure_date
        datetime departure_time
        datetime arrival_time
        varchar sale_status
        tinyint status
    }

    TRIP_STOP {
        bigint id PK
        bigint trip_id FK
        bigint station_id FK
        int stop_order
        datetime arrival_time
        datetime departure_time
        decimal base_price_from_origin
        tinyint status
    }

    COACH {
        bigint id PK
        bigint train_id FK
        int coach_number
        varchar coach_type
        decimal price_multiplier
        int total_seats
        tinyint status
    }

    SEAT {
        bigint id PK
        bigint coach_id FK
        varchar seat_number
        tinyint tier
        tinyint status
    }

    SEAT_ALLOCATION {
        bigint id PK
        bigint trip_id FK
        bigint seat_id FK
        int from_stop_order
        int to_stop_order
        varchar allocation_status
        varchar hold_token
        bigint user_id
        datetime expire_at
        bigint ticket_id FK
        bigint version
        tinyint status
    }

    BOOKING_ORDER {
        bigint id PK
        varchar order_code UK
        bigint user_id FK
        bigint trip_id FK
        bigint from_station_id FK
        bigint to_station_id FK
        decimal total_amount
        varchar order_status
        datetime expire_at
        bigint version
        tinyint status
    }

    TICKET {
        bigint id PK
        varchar ticket_code UK
        bigint order_id FK
        bigint trip_id FK
        bigint seat_id FK
        int from_stop_order
        int to_stop_order
        varchar passenger_name
        varchar passenger_id_number
        varchar passenger_type
        decimal original_price
        decimal discount_amount
        decimal final_price
        varchar ticket_status
        tinyint status
    }

    PAYMENT_TRANSACTION {
        bigint id PK
        varchar transaction_code UK
        bigint order_id FK
        varchar provider
        decimal amount
        varchar payment_status
        varchar provider_txn_no
        datetime paid_at
        tinyint status
    }

    TICKET_REFUND {
        bigint id PK
        bigint ticket_id FK
        decimal original_price
        decimal fee_percentage
        decimal fee_amount
        decimal refund_amount
        varchar reason
        varchar refund_status
        datetime refunded_at
        tinyint status
    }
```

### Script SQL Hoàn chỉnh (`vetautet_enterprise.sql`)

```sql
USE vetautet;
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `ticket_refund`;
DROP TABLE IF EXISTS `payment_transaction`;
DROP TABLE IF EXISTS `ticket`;
DROP TABLE IF EXISTS `booking_order`;
DROP TABLE IF EXISTS `seat_allocation`;
DROP TABLE IF EXISTS `trip_stop`;
DROP TABLE IF EXISTS `train_trip`;
DROP TABLE IF EXISTS `seat`;
DROP TABLE IF EXISTS `coach`;
DROP TABLE IF EXISTS `train`;
DROP TABLE IF EXISTS `station`;
DROP TABLE IF EXISTS `sys_user_role`;
DROP TABLE IF EXISTS `sys_role`;
DROP TABLE IF EXISTS `sys_user`;

-- ============================================================================
-- 1. BOUNDED CONTEXT: IDENTITY & ACCESS (IAM)
-- ============================================================================
CREATE TABLE `sys_user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `email` VARCHAR(100) NOT NULL,
    `phone` VARCHAR(15) NOT NULL,
    `password_hash` VARCHAR(255) NOT NULL,
    `full_name` VARCHAR(100) NOT NULL,
    `identity_number` VARCHAR(20) NOT NULL COMMENT 'CCCD 12 số hoặc Hộ chiếu',
    `account_state` VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL, LOCKED_BY_ADMIN',
    `status` TINYINT NOT NULL DEFAULT 1 COMMENT 'EN_Status: 0-INACTIVE, 1-ACTIVE, 2-DELETED',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_email` (`email`),
    UNIQUE KEY `uk_user_phone` (`phone`),
    UNIQUE KEY `uk_user_identity` (`identity_number`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sys_role` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `role_code` VARCHAR(30) NOT NULL COMMENT 'ROLE_PASSENGER, ROLE_STATION_STAFF, ROLE_ADMIN',
    `role_name` VARCHAR(100) NOT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `sys_user_role` (
    `user_id` BIGINT NOT NULL,
    `role_id` BIGINT NOT NULL,
    PRIMARY KEY (`user_id`, `role_id`),
    CONSTRAINT `fk_ur_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_ur_role` FOREIGN KEY (`role_id`) REFERENCES `sys_role` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 2. BOUNDED CONTEXT: TRAIN & SCHEDULE
-- ============================================================================
CREATE TABLE `station` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `station_code` VARCHAR(10) NOT NULL COMMENT 'SGO, NTR, QNG, DNA, VIN, HNO',
    `station_name` VARCHAR(100) NOT NULL,
    `city` VARCHAR(100) NOT NULL,
    `km_from_hanoi` INT NOT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_station_code` (`station_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `train` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `train_code` VARCHAR(20) NOT NULL COMMENT 'SE1, SE2, SE4, TN1',
    `train_type` VARCHAR(30) NOT NULL DEFAULT 'EXPRESS_SE' COMMENT 'EXPRESS_SE, LOCAL_TN',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_train_code` (`train_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `coach` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `train_id` BIGINT NOT NULL,
    `coach_number` INT NOT NULL COMMENT 'Toa số 1, 2, 3...',
    `coach_type` VARCHAR(30) NOT NULL COMMENT 'HARD_SEAT, SOFT_SEAT_AC, SLEEPER_6, SLEEPER_4',
    `price_multiplier` DECIMAL(5,2) NOT NULL DEFAULT 1.00,
    `total_seats` INT NOT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_train_coach` (`train_id`, `coach_number`),
    CONSTRAINT `fk_coach_train` FOREIGN KEY (`train_id`) REFERENCES `train` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `seat` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `coach_id` BIGINT NOT NULL,
    `seat_number` VARCHAR(15) NOT NULL COMMENT '01, 02 hoặc K1-T1',
    `tier` TINYINT NOT NULL DEFAULT 0 COMMENT '0: Ghế ngồi, 1: Tầng 1, 2: Tầng 2, 3: Tầng 3',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_coach_seat` (`coach_id`, `seat_number`),
    CONSTRAINT `fk_seat_coach` FOREIGN KEY (`coach_id`) REFERENCES `coach` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `train_trip` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `train_id` BIGINT NOT NULL,
    `trip_code` VARCHAR(30) NOT NULL COMMENT 'SE2-20270203',
    `departure_date` DATE NOT NULL,
    `departure_time` DATETIME NOT NULL,
    `arrival_time` DATETIME NOT NULL,
    `sale_status` VARCHAR(20) NOT NULL DEFAULT 'OPEN_FOR_SALE' COMMENT 'SCHEDULED, OPEN_FOR_SALE, DEPARTED, CANCELLED',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_trip_code` (`trip_code`),
    KEY `idx_trip_date_sale` (`departure_date`, `sale_status`, `status`),
    CONSTRAINT `fk_trip_train` FOREIGN KEY (`train_id`) REFERENCES `train` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `trip_stop` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `trip_id` BIGINT NOT NULL,
    `station_id` BIGINT NOT NULL,
    `stop_order` INT NOT NULL COMMENT 'Thứ tự ga dừng: 1, 2, 3...',
    `arrival_time` DATETIME NOT NULL,
    `departure_time` DATETIME NOT NULL,
    `base_price_from_origin` DECIMAL(12,2) NOT NULL COMMENT 'Giá cơ sở tích lũy từ ga xuất phát',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_trip_stop_order` (`trip_id`, `stop_order`),
    KEY `idx_trip_station` (`trip_id`, `station_id`),
    CONSTRAINT `fk_stop_trip` FOREIGN KEY (`trip_id`) REFERENCES `train_trip` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_stop_station` FOREIGN KEY (`station_id`) REFERENCES `station` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 3. BOUNDED CONTEXT: INVENTORY & RESERVATION (HIGH CONCURRENCY)
-- ============================================================================
CREATE TABLE `seat_allocation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `trip_id` BIGINT NOT NULL,
    `seat_id` BIGINT NOT NULL,
    `from_stop_order` INT NOT NULL,
    `to_stop_order` INT NOT NULL,
    `allocation_status` VARCHAR(20) NOT NULL COMMENT 'HELD, SOLD, RELEASED',
    `hold_token` VARCHAR(64) DEFAULT NULL,
    `user_id` BIGINT DEFAULT NULL,
    `expire_at` DATETIME(3) DEFAULT NULL,
    `ticket_id` BIGINT DEFAULT NULL,
    `version` BIGINT NOT NULL DEFAULT 0 COMMENT 'Optimistic Lock @Version',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_alloc_segment` (`trip_id`, `seat_id`, `allocation_status`, `from_stop_order`, `to_stop_order`),
    KEY `idx_alloc_expire` (`allocation_status`, `expire_at`),
    KEY `idx_alloc_token` (`hold_token`),
    CONSTRAINT `fk_alloc_trip` FOREIGN KEY (`trip_id`) REFERENCES `train_trip` (`id`),
    CONSTRAINT `fk_alloc_seat` FOREIGN KEY (`seat_id`) REFERENCES `seat` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 4. BOUNDED CONTEXT: BOOKING & PAYMENT
-- ============================================================================
CREATE TABLE `booking_order` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `order_code` VARCHAR(32) NOT NULL,
    `user_id` BIGINT NOT NULL,
    `trip_id` BIGINT NOT NULL,
    `from_station_id` BIGINT NOT NULL,
    `to_station_id` BIGINT NOT NULL,
    `total_amount` DECIMAL(12,2) NOT NULL,
    `order_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING_PAYMENT' COMMENT 'PENDING_PAYMENT, PAID, CANCELLED, EXPIRED',
    `expire_at` DATETIME(3) NOT NULL,
    `version` BIGINT NOT NULL DEFAULT 0,
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_code` (`order_code`),
    KEY `idx_order_user` (`user_id`, `order_status`, `created_at`),
    CONSTRAINT `fk_order_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
    CONSTRAINT `fk_order_trip` FOREIGN KEY (`trip_id`) REFERENCES `train_trip` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `ticket` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `ticket_code` VARCHAR(32) NOT NULL,
    `order_id` BIGINT NOT NULL,
    `trip_id` BIGINT NOT NULL,
    `seat_id` BIGINT NOT NULL,
    `from_stop_order` INT NOT NULL,
    `to_stop_order` INT NOT NULL,
    `passenger_name` VARCHAR(100) NOT NULL,
    `passenger_id_number` VARCHAR(20) NOT NULL,
    `passenger_type` VARCHAR(20) NOT NULL COMMENT 'ADULT, CHILD, STUDENT, ELDERLY',
    `original_price` DECIMAL(12,2) NOT NULL,
    `discount_amount` DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    `final_price` DECIMAL(12,2) NOT NULL,
    `ticket_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, ISSUED, CHECKED_IN, CANCELLED',
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ticket_code` (`ticket_code`),
    KEY `idx_ticket_anti_scalp` (`trip_id`, `passenger_id_number`, `ticket_status`),
    CONSTRAINT `fk_ticket_order` FOREIGN KEY (`order_id`) REFERENCES `booking_order` (`id`),
    CONSTRAINT `fk_ticket_trip` FOREIGN KEY (`trip_id`) REFERENCES `train_trip` (`id`),
    CONSTRAINT `fk_ticket_seat` FOREIGN KEY (`seat_id`) REFERENCES `seat` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `payment_transaction` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `transaction_code` VARCHAR(64) NOT NULL,
    `order_id` BIGINT NOT NULL,
    `provider` VARCHAR(20) NOT NULL COMMENT 'VNPAY, MOMO',
    `amount` DECIMAL(12,2) NOT NULL,
    `payment_status` VARCHAR(20) NOT NULL DEFAULT 'INIT' COMMENT 'INIT, SUCCESS, FAILED, REFUNDED',
    `provider_txn_no` VARCHAR(64) DEFAULT NULL,
    `raw_callback` JSON DEFAULT NULL,
    `paid_at` DATETIME(3) DEFAULT NULL,
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_txn_code` (`transaction_code`),
    KEY `idx_txn_order` (`order_id`),
    CONSTRAINT `fk_txn_order` FOREIGN KEY (`order_id`) REFERENCES `booking_order` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `ticket_refund` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `ticket_id` BIGINT NOT NULL,
    `original_price` DECIMAL(12,2) NOT NULL,
    `fee_percentage` DECIMAL(5,2) NOT NULL,
    `fee_amount` DECIMAL(12,2) NOT NULL,
    `refund_amount` DECIMAL(12,2) NOT NULL,
    `reason` VARCHAR(255) DEFAULT NULL,
    `refund_status` VARCHAR(20) NOT NULL DEFAULT 'COMPLETED' COMMENT 'PENDING, COMPLETED',
    `refunded_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `status` TINYINT NOT NULL DEFAULT 1,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_refund_ticket` (`ticket_id`),
    CONSTRAINT `fk_refund_ticket` FOREIGN KEY (`ticket_id`) REFERENCES `ticket` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 5. SEED DATA MẪU MÙA VÉ TẾT 2027
-- ============================================================================
INSERT INTO `sys_role` (`id`, `role_code`, `role_name`) VALUES
(1, 'ROLE_PASSENGER', 'Hành khách'),
(2, 'ROLE_ADMIN', 'Quản trị viên hệ thống');

-- Password mặc định: 123456
INSERT INTO `sys_user` (`id`, `email`, `phone`, `password_hash`, `full_name`, `identity_number`) VALUES
(1, 'admin@vetautet.vn', '0900000001', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Quản Trị Viên', '001090000001'),
(2, 'khachhang@gmail.com', '0912345678', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', 'Nguyễn Văn An', '051204001234');

INSERT INTO `sys_user_role` (`user_id`, `role_id`) VALUES (1, 2), (2, 1);

INSERT INTO `station` (`id`, `station_code`, `station_name`, `city`, `km_from_hanoi`) VALUES
(1, 'SGO', 'Ga Sài Gòn', 'TP. Hồ Chí Minh', 1726),
(2, 'NTR', 'Ga Nha Trang', 'Khánh Hòa', 1315),
(3, 'QNG', 'Ga Quảng Ngãi', 'Quảng Ngãi', 928),
(4, 'DNA', 'Ga Đà Nẵng', 'Đà Nẵng', 791),
(5, 'VIN', 'Ga Vinh', 'Nghệ An', 319),
(6, 'HNO', 'Ga Hà Nội', 'Hà Nội', 0);

INSERT INTO `train` (`id`, `train_code`, `train_type`) VALUES (1, 'SE2', 'EXPRESS_SE');

INSERT INTO `coach` (`id`, `train_id`, `coach_number`, `coach_type`, `price_multiplier`, `total_seats`) VALUES
(1, 1, 1, 'SOFT_SEAT_AC', 1.00, 12),
(2, 1, 2, 'SLEEPER_4', 1.60, 8);

INSERT INTO `seat` (`id`, `coach_id`, `seat_number`, `tier`) VALUES
(1, 1, '01', 0), (2, 1, '02', 0), (3, 1, '03', 0), (4, 1, '04', 0),
(5, 1, '05', 0), (6, 1, '06', 0), (7, 1, '07', 0), (8, 1, '08', 0),
(9, 1, '09', 0), (10, 1, '10', 0), (11, 1, '11', 0), (12, 1, '12', 0),
(13, 2, 'K1-T1', 1), (14, 2, 'K1-T2', 2), (15, 2, 'K2-T1', 1), (16, 2, 'K2-T2', 2),
(17, 2, 'K3-T1', 1), (18, 2, 'K3-T2', 2), (19, 2, 'K4-T1', 1), (20, 2, 'K4-T2', 2);

INSERT INTO `train_trip` (`id`, `train_id`, `trip_code`, `departure_date`, `departure_time`, `arrival_time`, `sale_status`) VALUES
(1, 1, 'SE2-20270203', '2027-02-03', '2027-02-03 19:30:00', '2027-02-05 05:30:00', 'OPEN_FOR_SALE');

INSERT INTO `trip_stop` (`trip_id`, `station_id`, `stop_order`, `arrival_time`, `departure_time`, `base_price_from_origin`) VALUES
(1, 1, 1, '2027-02-03 19:00:00', '2027-02-03 19:30:00', 0.00),
(1, 2, 2, '2027-02-04 03:15:00', '2027-02-04 03:25:00', 450000.00),
(1, 3, 3, '2027-02-04 11:40:00', '2027-02-04 11:50:00', 780000.00),
(1, 4, 4, '2027-02-04 14:20:00', '2027-02-04 14:40:00', 920000.00),
(1, 5, 5, '2027-02-04 23:10:00', '2027-02-04 23:20:00', 1350000.00),
(1, 6, 6, '2027-02-05 05:30:00', '2027-02-05 05:30:00', 1650000.00);

-- Ghế 01 (Toa 1) đã bán chặng 1 (Sài Gòn) -> 3 (Quảng Ngãi)
INSERT INTO `seat_allocation` (`trip_id`, `seat_id`, `from_stop_order`, `to_stop_order`, `allocation_status`, `version`) VALUES
(1, 1, 1, 3, 'SOLD', 0);

SET FOREIGN_KEY_CHECKS = 1;
```

---

## 3. Thiết kế Chi tiết Tầng Domain (OOP + SOLID)

Toàn bộ các class bên dưới nằm trong module `railway-ticketing-domain` (`dev.jamie.ddd.domain`):

### A. Value Objects (`model/vo`) — Bất biến & Tự kiểm tra hợp lệ
* **`SegmentRange` (`@Embeddable`):**
  * Thuộc tính: `fromStopOrder` (`Integer`), `toStopOrder` (`Integer`).
  * Hành vi OOP:
    * `validate()`: Đảm bảo `fromStopOrder > 0 && toStopOrder > fromStopOrder`.
    * `overlapsWith(SegmentRange other)`: Trả về `this.fromStopOrder < other.toStopOrder && other.fromStopOrder < this.toStopOrder`.

### B. Strategy & Policy (`service/policy`) — Chuẩn Open/Closed Principle
* **`PassengerDiscountPolicy` (Enum Strategy):**
  * `ADULT`: Tỷ lệ giảm `0%`.
  * `ELDERLY` (Người cao tuổi $\ge 60$): Tỷ lệ giảm `15%`.
  * `STUDENT` (Sinh viên): Tỷ lệ giảm `10%`.
  * `CHILD` (Trẻ em 6–10 tuổi): Tỷ lệ giảm `25%`.
  * Phương thức: `BigDecimal calculateFinalPrice(BigDecimal basePrice)`.
* **`TicketCancellationPolicy` (Domain Service):**
  * Phương thức `RefundCalculation calculateRefund(BigDecimal finalPrice, LocalDateTime departureTime, LocalDateTime cancelTime)`:
    * `hoursBefore = ChronoUnit.HOURS.between(cancelTime, departureTime)`
    * `hoursBefore >= 24` $\rightarrow$ Phí `10%`, hoàn `90%`.
    * `hoursBefore >= 4` $\rightarrow$ Phí `20%`, hoàn `80%`.
    * `hoursBefore < 4` $\rightarrow$ Ném `DomainException(ResultCode.CANCEL_TIME_EXPIRED)`.

### C. Rich Entities & Aggregates (`model/entity`)
* **`TrainTrip extends BaseEntity`:**
  * Phương thức: `boolean isOpenForSale()`, `BigDecimal calculateSegmentBasePrice(int fromStop, int toStop)` (tính hiệu giá giữa 2 ga dừng), `void assertCanBook(LocalDateTime now)` (chặn đặt vé nếu tàu sắp chạy dưới 30 phút).
* **`SeatAllocation extends BaseEntity`:**
  * Encapsulation: `@Setter(AccessLevel.NONE)` cho `allocationStatus`, `holdToken`, `expireAt`.
  * Factory Method: `SeatAllocation.createHold(tripId, seatId, segment, userId, holdToken, holdMinutes)`.
  * State Transitions:
    * `boolean isBlocking(SegmentRange requestedSegment, LocalDateTime now)`: Kiểm tra ghế có đang bị chiếm cho chặng khách hỏi hay không (`SOLD` hoặc `HELD` chưa quá hạn và giao chặng).
    * `void confirmSold(Long ticketId)`: Chuyển từ `HELD` $\rightarrow$ `SOLD`, xóa `expireAt`.
    * `void release()`: Chuyển sang `RELEASED` khi hết hạn 10 phút hoặc khách hủy vé.
* **`BookingOrder extends BaseEntity` (Aggregate Root):**
  * Chứa danh sách `List<Ticket> tickets` (`@OneToMany(mappedBy = "order", cascade = CascadeType.ALL)`).
  * Phương thức:
    * `void addTicket(Ticket ticket)`: Kiểm tra quy tắc vé Tết tối đa **4 vé / đơn hàng**, tự động cộng dồn `totalAmount`.
    * `void markAsPaid()`: Kiểm tra đơn chưa `EXPIRED`, chuyển `orderStatus = PAID` và kích hoạt toàn bộ `Ticket` bên trong sang `ISSUED`.

---

## 4. Thiết kế Hệ thống API & Chuẩn hóa `ResultCode`

Tất cả Controller nằm trong `dev.jamie.ddd.controller.http`, trả về `ResponseEntity<ResultMessage<T>>` thông qua `ResultUtil.data(...)` hoặc `ResultUtil.success()`.

### Bảng mở rộng `ResultCode` (Đồng bộ Frontend & Backend)

| Tên Enum | Mã `code` | HTTP Status | Message mặc định | Ngữ cảnh sử dụng |
| :--- | :--- | :--- | :--- | :--- |
| `SUCCESS` | `200` | `200 OK` | Thành công | Mọi API thành công |
| `UNAUTHORIZED` | `401` | `401 Unauthorized` | Phiên đăng nhập hết hạn | Thiếu hoặc sai JWT |
| `FORBIDDEN` | `403` | `403 Forbidden` | Không có quyền truy cập | User thường gọi API `/admin/**` |
| `TRIP_NOT_FOUND` | `30001` | `404 Not Found` | Không tìm thấy chuyến tàu | Sai `tripId` hoặc `tripCode` |
| `INVALID_ROUTE_SEGMENT` | `30002` | `400 Bad Request` | Hành trình ga đi/đến không hợp lệ | Ga đi trùng hoặc sau ga đến |
| `SEAT_NOT_AVAILABLE` | `30004` | `409 Conflict` | Ghế đã có người đặt hoặc đang được giữ | Trùng chặng với ghế `HELD`/`SOLD` |
| `SEAT_LOCK_CONFLICT` | `30006` | `409 Conflict` | Ghế đang được hành khách khác thao tác | Redisson không lấy được khóa |
| `HOLD_TOKEN_EXPIRED` | `30007` | `410 Gone` | Phiên giữ chỗ 10 phút đã hết hạn | Khách bấm đặt vé sau 10 phút |
| `MAX_TICKETS_EXCEEDED` | `30008` | `400 Bad Request` | Mỗi đơn đặt vé Tết tối đa 4 vé | Vượt giới hạn số vé/đơn |
| `DUPLICATE_PASSENGER_ID` | `30009` | `400 Bad Request` | Số CCCD này đã có vé trên chuyến tàu | Chống đầu cơ vé Tết |
| `CANCEL_TIME_EXPIRED` | `30010` | `400 Bad Request` | Đã quá thời hạn hủy vé trực tuyến | Hủy vé dưới 4h trước giờ chạy |
| `RATE_LIMIT_ERROR` | `5001` | `429 Too Many Requests` | Hệ thống đang quá tải, vui lòng thử lại sau giây lát | Resilience4j RateLimiter chặn |

### Danh sách Endpoint theo từng Bounded Context

1. **Auth & User (`AuthController`, `UserController`):**
   * `POST /api/v1/auth/register` — Đăng ký tài khoản hành khách.
   * `POST /api/v1/auth/login` — Đăng nhập, cấp `accessToken` + `refreshToken`.
   * `POST /api/v1/auth/logout` — Đưa JWT vào Redis Blacklist.
   * `GET /api/v1/users/me` — Lấy thông tin định danh hành khách.
2. **Schedule & Inventory (`ScheduleController`):**
   * `GET /api/v1/schedules/stations` — Danh sách ga (Cache L1 Local).
   * `GET /api/v1/schedules/trips/search?from=SGO&to=QNG&date=2027-02-03` — Tìm chuyến tàu + giá cước + số chỗ trống từng hạng toa (Cache L2 Redis + RateLimiter).
   * `GET /api/v1/schedules/trips/{tripId}/coaches/{coachId}/seats?fromStop=1&toStop=3` — Sơ đồ ghế chi tiết của toa theo chặng.
3. **Reservation & Booking (`ReservationController`, `OrderController`):**
   * `POST /api/v1/reservations/hold` — Giữ 1–4 ghế trong 10 phút (Redisson MultiLock + RateLimiter), trả về `holdToken`.
   * `DELETE /api/v1/reservations/{holdToken}/seats/{seatId}` — Nhả bớt 1 ghế khi khách đổi ý.
   * `POST /api/v1/orders` — Tạo đơn đặt vé từ `holdToken` + danh sách hành khách.
   * `GET /api/v1/orders/{orderCode}` — Chi tiết đơn hàng & trạng thái thanh toán.
4. **Payment & Ticket Management (`PaymentController`, `TicketController`, `AdminTripController`):**
   * `POST /api/v1/payments/vnpay/create` — Khởi tạo URL thanh toán VNPay.
   * `GET /api/v1/payments/vnpay-ipn` — Webhook xác nhận thanh toán Idempotent.
   * `GET /api/v1/tickets/my-tickets` — Danh sách vé điện tử của tôi.
   * `POST /api/v1/tickets/{ticketCode}/cancel` — Hủy vé & tính hoàn tiền.
   * `POST /api/v1/admin/trips` — Admin tạo chuyến tàu Tết mới.

---

## 5. Luồng Nghiệp vụ Cốt lõi (End-to-End Workflows)

### Workflow 1: Tìm kiếm Chuyến tàu & Tính Tồn kho theo Chặng
1. Khách chọn Ga đi (`SGO`, `stop_order = 1`), Ga đến (`QNG`, `stop_order = 3`) và Ngày đi (`2027-02-03`).
2. `TripSearchAppService` kiểm tra cache Redis key `TRIP:SEARCH:SGO:QNG:2027-02-03` (chống Cache Breakdown, Penetration & Avalanche).
3. Với mỗi chuyến tàu tìm được, hệ thống tính giá vé cơ sở của chặng:
   $$\text{SegmentBasePrice} = |\text{Price}(\text{to\_stop}) - \text{Price}(\text{from\_stop})|$$
4. Trạng thái từng ghế trong toa được đối chiếu với bảng `seat_allocation` theo điều kiện giao chặng: nếu tồn tại bản ghi `HELD` (chưa quá hạn) hoặc `SOLD` giao với `[from_stop, to_stop)`, ghế hiển thị màu xám (`OCCUPIED`); ngược lại hiển thị xanh (`AVAILABLE`).

### Workflow 2: Giữ chỗ Đồng thời cao (High-Concurrency Seat Hold)
1. **Lớp 1 - API Gateway / Resilience4j:** `@RateLimiter(name="seatHoldApi")` giới hạn tối đa request/giây. Request vượt ngưỡng nhận ngay HTTP `429` (`ResultCode.RATE_LIMIT_ERROR` - `5001`).
2. **Lớp 2 - Sắp xếp & Khóa phân tán Redisson:** Sắp xếp `seatId` theo thứ tự tăng dần (`[101, 102]`) rồi dùng `RedissonMultiLock` khóa lần lượt từng key `LOCK:SEAT:{tripId}:{seatId}` để loại bỏ hoàn toàn nguy cơ Deadlock.
3. **Lớp 3 - Kiểm tra trùng chặng (Double-Check):** Bên trong vùng khóa, truy vấn lại `seat_allocation` xem ghế có bị người khác giữ/mua trước đó vài mili-giây không. Nếu bị chiếm, ném lỗi `ResultCode.SEAT_LOCK_CONFLICT` (`30006`).
4. **Lớp 4 - Cấp phát giữ chỗ 10 phút:** Ghi `seat_allocation` với `allocation_status = HELD`, `hold_token = UUID`, `expire_at = now + 10 phút`, lưu key TTL trên Redis và trả `holdToken` về Frontend.

### Workflow 3: Tạo Đơn Đặt Vé & Áp dụng Luật Vé Tết
1. Xác thực `holdToken` còn hiệu lực và khớp đúng `userId` + danh sách `seatId`.
2. Áp dụng quy tắc chống đầu cơ vé Tết:
   * Một đơn hàng tối đa **4 vé** cho 1 chiều đi.
   * Mỗi số CCCD/Hộ chiếu chỉ được đứng tên **tối đa 1 vé** trên cùng một chuyến tàu (`trip_id`).
3. Áp dụng `PassengerDiscountPolicy` tính chiết khấu cho từng hành khách (`ADULT`, `ELDERLY`, `STUDENT`, `CHILD`).
4. Lưu `BookingOrder` (`PENDING_PAYMENT`) và các bản ghi `Ticket` (`PENDING`) trong cùng một `@Transactional`.

### Workflow 4: Thanh toán VNPay & Cơ chế Tự động Nhả ghế Quá hạn
* **Luồng thanh toán thành công (IPN Callback):** Verify chữ ký `vnp_SecureHash`, khóa Redisson theo `LOCK:ORDER:{orderCode}` đảm bảo Idempotent, cập nhật `BookingOrder` $\rightarrow$ `PAID`, `SeatAllocation` $\rightarrow$ `SOLD`, `Ticket` $\rightarrow$ `ISSUED` và xóa cache tồn kho trên Redis.
* **Luồng quá hạn thanh toán (Compensation Job):** Scheduled Worker chạy mỗi 15 giây quét các bản ghi `seat_allocation` có `allocation_status = HELD` và `expire_at < NOW()`, chuyển sang `RELEASED`, `booking_order.order_status` $\rightarrow$ `EXPIRED` và xóa cache sơ đồ ghế.

### Workflow 5: Hủy Vé & Hoàn Tiền Theo Quy Định Đường Sắt
1. Kiểm tra mốc giờ từ lúc hủy đến giờ tàu chạy (`trip.departure_time`) qua `TicketCancellationPolicy`:
   * $\ge 24\text{h}$: Phí **10%** (hoàn 90%).
   * $4\text{h} – 24\text{h}$: Phí **20%** (hoàn 80%).
   * $< 4\text{h}$: Từ chối hủy trực tuyến (`30010`).
2. Cập nhật `ticket.ticket_status = CANCELLED`, `seat_allocation.allocation_status = RELEASED`, tạo bản ghi `ticket_refund` và xóa cache Redis.

---

## 6. Kế hoạch Code Chi tiết theo Từng Sprint (Backend + Frontend)

| Sprint | Mục tiêu | Công việc cụ thể Backend (`railway-ticketing`) | Công việc cụ thể Frontend (`railway-ticketing-ui`) |
| :--- | :--- | :--- | :--- |
| **Sprint 1: Nền tảng Dữ liệu & Domain Core** | Hoàn tất DB + Entities + Policies | 1. Nạp script `vetautet_enterprise.sql` vào MySQL.<br>2. Tạo `TraceIdFilter` ở `controller/filter` và `logback-spring.xml` ở `start`.<br>3. Code toàn bộ `SegmentRange`, `PassengerDiscountPolicy`, Entities (`Station`, `Train`, `Coach`, `Seat`, `TrainTrip`, `TripStop`, `SeatAllocation`, `BookingOrder`, `Ticket`) và Repository Interfaces trong `domain`. | 1. Gom source vào `src/` (`app`, `features`, `shared`).<br>2. Viết `shared/api/http-client.ts` (Axios + Interceptor bóc tách `ResultMessage<T>`, gắn header `Authorization` và bắt mã `429`, `30006`).<br>3. Tạo `shared/providers/app-providers.tsx` (TanStack Query + Sonner). |
| **Sprint 2: Tra cứu Chuyến tàu & Sơ đồ Ghế** | Chạy thông luồng đọc tốc độ cao | 1. Implement Repositories trong `infrastructure/persistence`.<br>2. Viết `TripSearchAppService` + `SeatMapAppService` tính giá chặng và lọc ghế trống.<br>3. Bọc Cache 2 tầng (L1 Local cho `Station`, L2 Redis cho `TripSearch`) + `@RateLimiter`.<br>4. Mở `ScheduleController`. | 1. Dựng `features/schedule`: Form tìm chuyến tàu (Chọn ga đi/đến, ngày đi), thẻ `TrainTripCard`.<br>2. Dựng giao diện chọn toa (`CoachTabs`) và sơ đồ lưới ghế (`SeatMapGrid`) hiển thị trực quan ghế trống / đang giữ / đã bán. |
| **Sprint 3: Giữ chỗ Đồng thời cao (10 phút)** | Trái tim chịu tải cao của hệ thống | 1. Viết `SeatHoldAppService` dùng `RedissonMultiLock` sắp xếp `seatId` tăng dần để khóa chống Deadlock.<br>2. Ghi `SeatAllocation` (`HELD`, `expireAt = +10m`) và key TTL trên Redis.<br>3. Viết `SeatExpirationJob` (`@Scheduled` mỗi 15s) giải phóng ghế quá hạn.<br>4. Mở `ReservationController`. | 1. Dựng `features/booking/store` (Zustand) lưu giỏ ghế đang chọn và `holdToken`.<br>2. Component `SeatHoldCountdown` đếm ngược 10:00, tự động xóa giỏ và refetch sơ đồ ghế khi hết giờ hoặc gặp lỗi `30006` / `429`. |
| **Sprint 4: Bảo mật JWT, RBAC & Tạo Đơn Vé Tết** | Định danh hành khách & Luật chống đầu cơ | 1. Cấu hình Spring Security + `JwtAuthenticationFilter` + Redis Token Blacklist.<br>2. Viết `AuthAppService` (`/register`, `/login`, `/logout`).<br>3. Viết `OrderAppService` kiểm tra `holdToken`, áp dụng luật 1 CCCD/1 vé/chuyến và `PassengerDiscountPolicy`.<br>4. Mở `AuthController` & `OrderController`. | 1. Dựng `features/auth`: Trang Đăng nhập/Đăng ký, bảo vệ trang `/checkout` bằng `middleware.ts`.<br>2. Form nhập thông tin hành khách (`react-hook-form` + `zod` validate CCCD 12 số, chọn đối tượng giảm giá) và gọi `POST /orders`. |
| **Sprint 5: Thanh toán VNPay & Hủy/Hoàn Vé** | Khép kín vòng đời giao dịch | 1. Implement `VNPayGatewayAdapter` trong `infrastructure` tạo URL thanh toán và kiểm tra chữ ký HMAC-SHA512 ở IPN.<br>2. Viết `PaymentAppService` khóa Redisson theo `orderCode` xử lý IPN Idempotent.<br>3. Viết `TicketCancellationAppService` áp dụng `TicketCancellationPolicy` và trả ghế về kho. | 1. Màn hình `/payment-result` nhận redirect từ VNPay và hiển thị vé điện tử kèm mã QR.<br>2. Trang **Vé của tôi** (`/my-tickets`) hiển thị lịch sử vé và modal xác nhận hủy vé (hiển thị rõ số tiền phạt và số tiền hoàn lại). |
| **Sprint 6: ELK Logging & JMeter Load Test** | Giám sát phân tán & Kiểm thử chịu tải | 1. Bổ sung `elasticsearch`, `kibana`, `filebeat` vào Docker Compose, thu thập file `logs/railway-ticketing.json`.<br>2. Chạy JMeter giả lập 1.000 concurrent users tranh mua 10 ghế tàu Tết, truy vết `traceId` trên Kibana và theo dõi Grafana. | 1. Tinh chỉnh trải nghiệm UX khi server báo quá tải (`429`) và hoàn thiện giao diện responsive trên mobile. |