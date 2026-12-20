-- 개발 및 시연 전용 SQL입니다. Flyway 자동 실행 경로에 두지 않습니다.
-- 상품의 실제 카테고리가 1차 카테고리이거나 하위 카테고리인 경우 모두
-- categories.parent_category_id를 따라 1차 category_code를 기준으로 분배합니다.
--
-- DEFAULT/FREE 기본 옵션 하나만 가진 지원 카테고리 상품만 대상으로 합니다.
-- 기존 기본 옵션 ID는 첫 사이즈 옵션(display_order = 0)에 유지합니다.
-- 재고는 해당 기본 옵션의 현재 stock_quantity를 나눠 배분하며 products는 수정하지 않습니다.
-- 기존 옵션 중 장바구니 또는 주문에서 참조되는 옵션이 있다면 이 SQL을 실행하기 전에
-- 참조 관계와 옵션 ID 변경 영향을 확인해야 합니다. 본 스크립트는 첫 옵션 ID를 보존하지만
-- 그 옵션의 size를 FREE에서 첫 시연 사이즈로 변경합니다.

DROP TEMPORARY TABLE IF EXISTS `tmp_product_option_demo_sizes`;
DROP TEMPORARY TABLE IF EXISTS `tmp_product_option_demo_targets`;

CREATE TEMPORARY TABLE `tmp_product_option_demo_sizes` (
    `category_code` VARCHAR(50) NOT NULL,
    `display_order` INT NOT NULL,
    `size_value` VARCHAR(30) NOT NULL,
    PRIMARY KEY (`category_code`, `display_order`)
) ENGINE=InnoDB;

CREATE TEMPORARY TABLE `tmp_product_option_demo_targets` (
    `base_option_id` BIGINT NOT NULL,
    `product_id` BIGINT NOT NULL,
    `category_code` VARCHAR(50) NOT NULL,
    `stock_quantity` INT NOT NULL,
    `is_active` BOOLEAN NOT NULL,
    `option_count` INT NOT NULL,
    PRIMARY KEY (`base_option_id`),
    UNIQUE KEY `uq_tmp_product_option_demo_product` (`product_id`)
) ENGINE=InnoDB;

INSERT INTO `tmp_product_option_demo_sizes` (`category_code`, `display_order`, `size_value`)
VALUES
    ('TOP', 0, 'S'),
    ('TOP', 1, 'M'),
    ('TOP', 2, 'L'),
    ('TOP', 3, 'XL'),
    ('OUTER', 0, 'S'),
    ('OUTER', 1, 'M'),
    ('OUTER', 2, 'L'),
    ('OUTER', 3, 'XL'),
    ('BOTTOM', 0, 'S'),
    ('BOTTOM', 1, 'M'),
    ('BOTTOM', 2, 'L'),
    ('BOTTOM', 3, 'XL'),
    ('DRESS_SKIRT', 0, 'S'),
    ('DRESS_SKIRT', 1, 'M'),
    ('DRESS_SKIRT', 2, 'L'),
    ('SHOES', 0, '230'),
    ('SHOES', 1, '240'),
    ('SHOES', 2, '250'),
    ('SHOES', 3, '260'),
    ('SHOES', 4, '270'),
    ('SHOES', 5, '280');

START TRANSACTION;

-- 대상의 현재 옵션 재고를 트랜잭션 안에서 한 번 읽어 분배 기준으로 고정합니다.
INSERT INTO `tmp_product_option_demo_targets` (
    `base_option_id`,
    `product_id`,
    `category_code`,
    `stock_quantity`,
    `is_active`,
    `option_count`
)
SELECT
    base_option.`product_option_id`,
    product.`product_id`,
    top_category.`category_code`,
    base_option.`stock_quantity`,
    base_option.`is_active`,
    COUNT(size_map.`display_order`)
FROM `product_options` AS base_option
JOIN `products` AS product
    ON product.`product_id` = base_option.`product_id`
JOIN `categories` AS product_category
    ON product_category.`category_id` = product.`category_id`
JOIN `categories` AS top_category
    ON top_category.`category_id` = COALESCE(
        product_category.`parent_category_id`,
        product_category.`category_id`
    )
JOIN `tmp_product_option_demo_sizes` AS size_map
    ON size_map.`category_code` = top_category.`category_code`
WHERE base_option.`color` = 'DEFAULT'
  AND base_option.`size` = 'FREE'
  AND NOT EXISTS (
      SELECT 1
      FROM `product_options` AS other_option
      WHERE other_option.`product_id` = base_option.`product_id`
        AND other_option.`product_option_id` <> base_option.`product_option_id`
  )
GROUP BY
    base_option.`product_option_id`,
    product.`product_id`,
    top_category.`category_code`,
    base_option.`stock_quantity`,
    base_option.`is_active`;

-- 기존 기본 옵션 ID를 display_order 0의 첫 사이즈 옵션에 재사용합니다.
UPDATE `product_options` AS base_option
JOIN `tmp_product_option_demo_targets` AS target
    ON target.`base_option_id` = base_option.`product_option_id`
JOIN `tmp_product_option_demo_sizes` AS first_size
    ON first_size.`category_code` = target.`category_code`
   AND first_size.`display_order` = 0
SET base_option.`size` = first_size.`size_value`,
    base_option.`stock_quantity` = target.`stock_quantity` DIV target.`option_count`
        + IF(MOD(target.`stock_quantity`, target.`option_count`) > 0, 1, 0),
    base_option.`display_order` = 0
WHERE base_option.`color` = 'DEFAULT'
  AND base_option.`size` = 'FREE';

-- 나머지 옵션을 추가합니다. 앞선 display_order가 재고 나머지 1개를 먼저 받습니다.
INSERT INTO `product_options` (
    `product_id`,
    `color`,
    `size`,
    `stock_quantity`,
    `is_active`,
    `display_order`
)
SELECT
    target.`product_id`,
    'DEFAULT',
    size_map.`size_value`,
    target.`stock_quantity` DIV target.`option_count`
        + IF(size_map.`display_order` < MOD(target.`stock_quantity`, target.`option_count`), 1, 0),
    target.`is_active`,
    size_map.`display_order`
FROM `tmp_product_option_demo_targets` AS target
JOIN `tmp_product_option_demo_sizes` AS size_map
    ON size_map.`category_code` = target.`category_code`
WHERE size_map.`display_order` > 0
ORDER BY target.`product_id`, size_map.`display_order`;

COMMIT;

DROP TEMPORARY TABLE `tmp_product_option_demo_targets`;
DROP TEMPORARY TABLE `tmp_product_option_demo_sizes`;
