-- 1. Flyway 전체 적용 상태 (V9 행의 success = 1 여부를 확인합니다.)
SELECT
    `installed_rank`,
    `version`,
    `description`,
    `type`,
    `script`,
    `success`
FROM `flyway_schema_history`
ORDER BY `installed_rank`;

-- 2. 전체 상품 수와 전체 옵션 수
SELECT
    (SELECT COUNT(*) FROM `products`) AS `product_count`,
    (SELECT COUNT(*) FROM `product_options`) AS `product_option_count`;

-- 3. 옵션이 없는 상품
SELECT product.`product_id`, product.`product_name`
FROM `products` AS product
LEFT JOIN `product_options` AS product_option
    ON product_option.`product_id` = product.`product_id`
WHERE product_option.`product_option_id` IS NULL
ORDER BY product.`product_id`;

-- 4. 상품 재고와 옵션 재고 합계가 일치하지 않는 상품
SELECT
    product.`product_id`,
    product.`product_name`,
    product.`stock_quantity` AS `product_stock_quantity`,
    COALESCE(SUM(product_option.`stock_quantity`), 0) AS `option_stock_quantity`
FROM `products` AS product
LEFT JOIN `product_options` AS product_option
    ON product_option.`product_id` = product.`product_id`
GROUP BY product.`product_id`, product.`product_name`, product.`stock_quantity`
HAVING product.`stock_quantity` <> COALESCE(SUM(product_option.`stock_quantity`), 0)
ORDER BY product.`product_id`;

-- 5. 중복 상품/색상/사이즈 옵션
SELECT
    `product_id`,
    `color`,
    `size`,
    COUNT(*) AS `duplicate_count`
FROM `product_options`
GROUP BY `product_id`, `color`, `size`
HAVING COUNT(*) > 1
ORDER BY `product_id`, `color`, `size`;

-- 6. 음수 옵션 재고
SELECT `product_option_id`, `product_id`, `color`, `size`, `stock_quantity`
FROM `product_options`
WHERE `stock_quantity` < 0
ORDER BY `product_id`, `display_order`;

-- 7. 1차 카테고리별 상품 수와 옵션 수
SELECT
    top_category.`category_code`,
    COUNT(DISTINCT product.`product_id`) AS `product_count`,
    COUNT(product_option.`product_option_id`) AS `product_option_count`
FROM `products` AS product
JOIN `categories` AS product_category
    ON product_category.`category_id` = product.`category_id`
JOIN `categories` AS top_category
    ON top_category.`category_id` = COALESCE(
        product_category.`parent_category_id`,
        product_category.`category_id`
    )
LEFT JOIN `product_options` AS product_option
    ON product_option.`product_id` = product.`product_id`
GROUP BY top_category.`category_code`
ORDER BY top_category.`category_code`;

-- 8. 카테고리별 상품 옵션 샘플 (1차 카테고리별 최대 10개 옵션 행)
WITH ranked_options AS (
    SELECT
        top_category.`category_code`,
        product.`product_id`,
        product.`product_name`,
        product_option.`product_option_id`,
        product_option.`color`,
        product_option.`size`,
        product_option.`stock_quantity`,
        product_option.`display_order`,
        ROW_NUMBER() OVER (
            PARTITION BY top_category.`category_code`
            ORDER BY product.`product_id`, product_option.`display_order`, product_option.`product_option_id`
        ) AS `sample_row_number`
    FROM `products` AS product
    JOIN `categories` AS product_category
        ON product_category.`category_id` = product.`category_id`
    JOIN `categories` AS top_category
        ON top_category.`category_id` = COALESCE(
            product_category.`parent_category_id`,
            product_category.`category_id`
        )
    JOIN `product_options` AS product_option
        ON product_option.`product_id` = product.`product_id`
)
SELECT
    `category_code`,
    `product_id`,
    `product_name`,
    `product_option_id`,
    `color`,
    `size`,
    `stock_quantity`,
    `display_order`
FROM ranked_options
WHERE `sample_row_number` <= 10
ORDER BY `category_code`, `sample_row_number`;
