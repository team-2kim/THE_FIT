-- THE FIT | V7 | 가상 피팅 및 스타일링 리포트

CREATE TABLE `virtual_fittings` (
    `fitting_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '가상 피팅 고유 식별자',
    `member_id` BIGINT NOT NULL COMMENT '피팅을 요청한 회원 식별자',
    `image_id` BIGINT NOT NULL COMMENT '피팅에 사용한 회원 전신사진 식별자',
    `request_id` VARCHAR(36) NOT NULL COMMENT 'AI 가상 피팅 요청 추적 UUID',
    `fitting_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, PROCESSING, COMPLETED, FAILED',
    `result_image_key` VARCHAR(512) NULL DEFAULT NULL COMMENT '객체 스토리지 피팅 결과 이미지 저장 경로',
    `model_version` VARCHAR(100) NULL DEFAULT NULL COMMENT '가상 피팅 생성 모델 버전',
    `is_saved` BOOLEAN NOT NULL DEFAULT FALSE COMMENT '코디 보관함 저장 여부',
    `saved_at` DATETIME NULL DEFAULT NULL COMMENT '코디 보관함 저장 일시',
    `error_code` VARCHAR(100) NULL DEFAULT NULL COMMENT '가상 피팅 실패 원인 코드',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '가상 피팅 요청 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '가상 피팅 정보 수정 일시',
    `completed_at` DATETIME NULL DEFAULT NULL COMMENT '가상 피팅 생성 완료 일시',
    `deleted_at` DATETIME NULL DEFAULT NULL COMMENT '가상 피팅 결과 삭제 일시',
    PRIMARY KEY (fitting_id),
    UNIQUE KEY uk_virtual_fittings_request_id (request_id),
    KEY idx_fittings_member_created (member_id, created_at),
    KEY idx_fittings_member_saved (member_id, is_saved, saved_at),
    CONSTRAINT fk_fittings_member FOREIGN KEY (member_id) REFERENCES members (member_id),
    CONSTRAINT fk_fittings_image FOREIGN KEY (image_id) REFERENCES member_images (image_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `virtual_fitting_products` (
    `fitting_id` BIGINT NOT NULL COMMENT '가상 피팅 고유 식별자',
    `product_id` BIGINT NOT NULL COMMENT '착용 상품 고유 식별자',
    `garment_category` VARCHAR(20) NOT NULL COMMENT 'TOP, BOTTOM, OUTER, DRESS, SHOES',
    `display_order` INT NOT NULL COMMENT 'AI 요청 상품 및 이미지 전달 순서, 0부터 시작',
    PRIMARY KEY (fitting_id, product_id),
    UNIQUE KEY uk_fitting_product_order (fitting_id, display_order),
    CONSTRAINT fk_fitting_products_fitting FOREIGN KEY (fitting_id) REFERENCES virtual_fittings (fitting_id),
    CONSTRAINT fk_fitting_products_product FOREIGN KEY (product_id) REFERENCES products (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `styling_reports` (
    `report_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '스타일링 리포트 고유 식별자',
    `fitting_id` BIGINT NOT NULL COMMENT '분석 대상 가상 피팅 식별자',
    `request_id` VARCHAR(36) NOT NULL COMMENT 'AI 스타일링 분석 요청 추적 UUID',
    `report_status` VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, PROCESSING, COMPLETED, FAILED',
    `analysis_type` VARCHAR(20) NULL DEFAULT NULL COMMENT 'PERSONALIZED, GENERAL',
    `summary` TEXT NULL DEFAULT NULL COMMENT '전체 코디 어울림 분석 요약',
    `product_analyses` JSON NULL DEFAULT NULL COMMENT '상품별 어울림 근거 및 디자인 요소',
    `styling_tips` JSON NULL DEFAULT NULL COMMENT '스타일링 조언 목록',
    `alternative_suggestions` JSON NULL DEFAULT NULL COMMENT '대안 코디 제안 목록',
    `report_version` VARCHAR(50) NULL DEFAULT NULL COMMENT '스타일링 리포트 응답 규격 버전',
    `model_version` VARCHAR(100) NULL DEFAULT NULL COMMENT '스타일링 분석 AI 모델 버전',
    `error_code` VARCHAR(100) NULL DEFAULT NULL COMMENT '스타일링 리포트 생성 실패 원인 코드',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '스타일링 리포트 요청 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '스타일링 리포트 수정 일시',
    `completed_at` DATETIME NULL DEFAULT NULL COMMENT '스타일링 리포트 생성 완료 일시',
    PRIMARY KEY (report_id),
    UNIQUE KEY uk_styling_reports_fitting_id (fitting_id),
    UNIQUE KEY uk_styling_reports_request_id (request_id),
    CONSTRAINT fk_reports_fitting FOREIGN KEY (fitting_id) REFERENCES virtual_fittings (fitting_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
