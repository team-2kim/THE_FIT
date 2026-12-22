CREATE TABLE `orders` (
    `order_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '주문 고유 식별자',
    `order_number` VARCHAR(64) NOT NULL COMMENT '외부 노출 및 결제 연동용 주문번호',
    `order_request_id` VARCHAR(100) NOT NULL COMMENT '회원별 주문 요청 멱등 식별자',
    `request_fingerprint` CHAR(64) NOT NULL COMMENT '동일 주문 요청 식별자의 요청 내용 검증값',
    `member_id` BIGINT NOT NULL COMMENT '주문 회원 고유 식별자',
    `order_type` VARCHAR(20) NOT NULL COMMENT '주문 유형, CART 또는 DIRECT',
    `order_status` VARCHAR(30) NOT NULL DEFAULT 'PENDING_PAYMENT' COMMENT '주문 상태',
    `total_product_amount` INT NOT NULL COMMENT '주문 상품 금액 합계',
    `shipping_fee` INT NOT NULL DEFAULT 0 COMMENT '주문 배송비',
    `total_amount` INT NOT NULL COMMENT '최종 결제 예정 금액',
    `recipient_name` VARCHAR(50) NOT NULL COMMENT '주문 당시 수령인 이름',
    `recipient_phone` VARCHAR(20) NOT NULL COMMENT '주문 당시 수령인 연락처',
    `postal_code` VARCHAR(10) NOT NULL COMMENT '주문 당시 배송지 우편번호',
    `address` VARCHAR(255) NOT NULL COMMENT '주문 당시 기본 배송 주소',
    `address_detail` VARCHAR(255) NULL COMMENT '주문 당시 상세 배송 주소',
    `delivery_request` VARCHAR(255) NULL COMMENT '주문 배송 요청사항',
    `payment_expires_at` DATETIME NOT NULL COMMENT '결제 대기 만료 일시',
    `paid_at` DATETIME NULL COMMENT '결제 완료 일시',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '주문 생성 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '주문 최종 수정 일시',

    CONSTRAINT `pk_orders`
        PRIMARY KEY (`order_id`),
    CONSTRAINT `uq_orders_order_number`
        UNIQUE (`order_number`),
    CONSTRAINT `uq_orders_member_request`
        UNIQUE (`member_id`, `order_request_id`),
    CONSTRAINT `fk_orders_member`
        FOREIGN KEY (`member_id`)
        REFERENCES `members` (`member_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `chk_orders_total_product_amount_nonnegative`
        CHECK (`total_product_amount` >= 0),
    CONSTRAINT `chk_orders_shipping_fee_nonnegative`
        CHECK (`shipping_fee` >= 0),
    CONSTRAINT `chk_orders_total_amount_nonnegative`
        CHECK (`total_amount` >= 0),
    CONSTRAINT `chk_orders_total_amount_matches`
        CHECK (`total_amount` = `total_product_amount` + `shipping_fee`),
    INDEX `idx_orders_member_created` (`member_id`, `created_at`, `order_id`),
    INDEX `idx_orders_status_expiration` (`order_status`, `payment_expires_at`, `order_id`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='회원별 주문 기본 정보, 결제 예정 금액 및 주문 당시 배송지 관리';

CREATE TABLE `order_items` (
    `order_item_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '주문 상품 고유 식별자',
    `order_id` BIGINT NOT NULL COMMENT '주문 고유 식별자',
    `product_option_id` BIGINT NOT NULL COMMENT '주문 상품 옵션 고유 식별자',
    `source_cart_item_id` BIGINT NULL COMMENT '주문 생성 시 원본 장바구니 항목 식별자',
    `product_name` VARCHAR(255) NOT NULL COMMENT '주문 당시 상품명',
    `image_url` VARCHAR(2048) NULL COMMENT '주문 당시 상품 이미지 객체 키 또는 영구 URL',
    `color` VARCHAR(50) NOT NULL COMMENT '주문 당시 상품 색상',
    `size` VARCHAR(30) NOT NULL COMMENT '주문 당시 상품 사이즈',
    `unit_price` INT NOT NULL COMMENT '주문 당시 상품 단가',
    `quantity` INT NOT NULL COMMENT '주문 상품 수량',
    `total_price` INT NOT NULL COMMENT '주문 상품별 합계 금액',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '주문 상품 생성 일시',

    CONSTRAINT `pk_order_items`
        PRIMARY KEY (`order_item_id`),
    CONSTRAINT `uq_order_items_order_option`
        UNIQUE (`order_id`, `product_option_id`),
    CONSTRAINT `fk_order_items_order`
        FOREIGN KEY (`order_id`)
        REFERENCES `orders` (`order_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `fk_order_items_product_option`
        FOREIGN KEY (`product_option_id`)
        REFERENCES `product_options` (`product_option_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `chk_order_items_unit_price_nonnegative`
        CHECK (`unit_price` >= 0),
    CONSTRAINT `chk_order_items_quantity_positive`
        CHECK (`quantity` > 0),
    CONSTRAINT `chk_order_items_total_price_nonnegative`
        CHECK (`total_price` >= 0),
    CONSTRAINT `chk_order_items_total_price_matches`
        CHECK (`total_price` = `unit_price` * `quantity`),
    INDEX `idx_order_items_order` (`order_id`, `order_item_id`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='주문별 상품 옵션 및 주문 당시 상품 정보 관리';
