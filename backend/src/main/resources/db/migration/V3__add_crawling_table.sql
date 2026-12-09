CREATE TABLE `collected_products` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '수집 상품 고유 식별자',
    `source` VARCHAR(30) NOT NULL DEFAULT 'MUSINSA' COMMENT '상품 수집 출처',
    `source_product_id` VARCHAR(100) NOT NULL COMMENT '출처의 원본 상품번호',
    `source_product_url` VARCHAR(2048) NOT NULL COMMENT '원본 상품 상세 URL',
    `name` VARCHAR(255) NOT NULL COMMENT '수집한 상품명',
    `brand_name` VARCHAR(255) NULL COMMENT '수집한 브랜드명',
    `source_category_code` VARCHAR(100) NULL COMMENT '출처의 원본 카테고리 코드',
    `source_style_tags` JSON NULL COMMENT '출처의 스타일 해시태그 배열',
    `list_price` INT UNSIGNED NULL COMMENT '할인 전 정가(원)',
    `sale_price` INT UNSIGNED NULL COMMENT '수집 시점 판매가(원)',
    `images` JSON NULL COMMENT '이미지별 원본 URL, S3 키, 표시 순서, 대표 여부 및 페이지 내 위치를 담은 배열',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '최초 수집 시각',
    `last_collected_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '마지막 수집 성공 시각',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_collected_products_source_product` (`source`, `source_product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='외부 상품 수집 테이블';