CREATE TABLE `product_options` (
    `product_option_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '상품 옵션 고유 식별자',
    `product_id` BIGINT NOT NULL COMMENT '상품 고유 식별자',
    `color` VARCHAR(50) NOT NULL DEFAULT 'DEFAULT' COMMENT '상품 색상, DEFAULT는 별도 색상 선택 없음',
    `size` VARCHAR(30) NOT NULL DEFAULT 'FREE' COMMENT '상품 사이즈, FREE는 단일 사이즈',
    `stock_quantity` INT NOT NULL DEFAULT 0 COMMENT '옵션별 판매 가능 재고 수량',
    `is_active` BOOLEAN NOT NULL DEFAULT TRUE COMMENT '상품 옵션 판매 활성화 여부',
    `display_order` INT NOT NULL DEFAULT 0 COMMENT '상품 옵션 노출 순서',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '상품 옵션 등록 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '상품 옵션 최종 수정 일시',

    CONSTRAINT `pk_product_options`
        PRIMARY KEY (`product_option_id`),
    CONSTRAINT `fk_products_to_product_options`
        FOREIGN KEY (`product_id`)
        REFERENCES `products` (`product_id`)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT `uq_product_option_color_size`
        UNIQUE (`product_id`, `color`, `size`),
    CONSTRAINT `chk_product_options_stock_nonnegative`
        CHECK (`stock_quantity` >= 0),
    CONSTRAINT `chk_product_options_display_order_nonnegative`
        CHECK (`display_order` >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='상품별 색상, 사이즈 및 옵션별 재고 관리';

-- 기존 상품 재고 총량을 기본 옵션 하나에 그대로 이전합니다.
INSERT INTO `product_options` (
    `product_id`,
    `color`,
    `size`,
    `stock_quantity`,
    `is_active`,
    `display_order`
)
SELECT
    `product_id`,
    'DEFAULT',
    'FREE',
    `stock_quantity`,
    TRUE,
    0
FROM `products`;
