CREATE TABLE `cart_items` (
    `cart_item_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '장바구니 항목 고유 식별자',
    `member_id` BIGINT NOT NULL COMMENT '회원 고유 식별자',
    `product_option_id` BIGINT NOT NULL COMMENT '상품 옵션 고유 식별자',
    `quantity` INT NOT NULL DEFAULT 1 COMMENT '장바구니에 담은 상품 수량',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '장바구니 등록 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '장바구니 최종 수정 일시',

    CONSTRAINT `pk_cart_items`
        PRIMARY KEY (`cart_item_id`),
    CONSTRAINT `fk_cart_items_member`
        FOREIGN KEY (`member_id`)
        REFERENCES `members` (`member_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `fk_cart_items_product_option`
        FOREIGN KEY (`product_option_id`)
        REFERENCES `product_options` (`product_option_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `uq_cart_items_member_product_option`
        UNIQUE (`member_id`, `product_option_id`),
    CONSTRAINT `chk_cart_items_quantity_positive`
        CHECK (`quantity` > 0),
    KEY `idx_cart_items_member_created` (`member_id`, `created_at`, `cart_item_id`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='회원별 장바구니 상품 옵션 및 수량 관리';
