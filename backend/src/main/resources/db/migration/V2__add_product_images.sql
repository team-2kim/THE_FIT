-- 상품 이미지 테이블 생성
CREATE TABLE product_images (
    product_image_id BIGINT AUTO_INCREMENT NOT NULL
        COMMENT '상품 이미지 고유 식별자',
    product_id BIGINT NOT NULL
        COMMENT '상품 고유 식별자, FK',
    image_url VARCHAR(2048) NOT NULL
        COMMENT '상품 이미지 URL',
    display_order INT NOT NULL
        COMMENT '이미지 표시 순서(0: 대표 이미지, 1 이상: 상세 이미지)',

    CONSTRAINT pk_product_images
        PRIMARY KEY (product_image_id),

    CONSTRAINT fk_products_to_product_images
        FOREIGN KEY (product_id)
        REFERENCES products (product_id),

    CONSTRAINT uq_product_image_order
        UNIQUE (product_id, display_order)
);

-- 기존 상품 이미지 데이터를 대표 이미지로 이전
INSERT INTO product_images (product_id, image_url, display_order)
SELECT product_id, image_url, 0
FROM products;

-- 기존 상품 이미지 컬럼 삭제
ALTER TABLE products
DROP COLUMN image_url;