CREATE TABLE `body_profiles` (
	`member_id`	BIGINT	NOT NULL	COMMENT '회원 고유 식별자, AUTO_INCREMENT',
	`survey_version`	INT	NOT NULL	DEFAULT 1	COMMENT '체형 설문 문항 버전',
	`survey_answers`	JSON	NOT NULL	COMMENT '분석에 사용될 확정 설문 7문항의 응답',
	`body_type`	VARCHAR(30)	NULL	COMMENT 'STRAIGHT, WAVE, NATURAL, 판정 보류 시 NULL',
	`body_tags`	JSON	NULL	COMMENT '체형 특성 및 선호 태그',
	`type_scores`	JSON	NULL	COMMENT '유형별 획득 점수 및 단독 근거 개수',
	`analysis_text`	TEXT	NULL	COMMENT '체형 분석 설명',
	`classification_version`	VARCHAR(50)	NULL	COMMENT '체형 분석 배점 및 판정 규칙 버전',
	`analysis_status`	VARCHAR(20)	NOT NULL	DEFAULT PENDING	COMMENT 'PENDING, PROCESSING, COMPLETED, INCONCLUSIVE, FAILED',
	`analyzed_at`	DATETIME	NULL	COMMENT '체형 분석 완료 일시, 판정 보류 포함',
	`created_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP	COMMENT '프로필 생성 일시',
	`updated_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP	COMMENT '프로필 수정 일시'
);

CREATE TABLE `members` (
	`member_id`	BIGINT AUTO_INCREMENT	NOT NULL	COMMENT '회원 고유 식별자, AUTO_INCREMENT',
	`email`	VARCHAR(255) UNIQUE	NOT NULL	COMMENT '로그인 이메일, UNIQUE',
	`password`	VARCHAR(255)	NOT NULL	COMMENT '비밀번호 해시값 (BCrypt)',
	`name`	VARCHAR(50)	NULL	COMMENT '회원 본인 실명',
	`nickname`	VARCHAR(20)	NOT NULL	COMMENT '서비스 내 표시 이름',
	`phone`	VARCHAR(20)	NULL	COMMENT '회원 본인 연락처',
	`role`	VARCHAR(20)	NOT NULL	DEFAULT USER	COMMENT 'USER: 일반 회원, ADMIN: 관리자',
	`status`	VARCHAR(20)	NOT NULL	DEFAULT ACTIVE	COMMENT 'ACTIVE: 정상, WITHDRAWN: 탈퇴',
	`created_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP	COMMENT '회원 가입 일시',
	`updated_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP	COMMENT '최종 수정 일시, ON UPDATE CURRENT_TIMESTAMP',
	`deleted_at`	DATETIME	NULL	COMMENT '회원 탈퇴 일시'
);

CREATE TABLE `member_images` (
	`image_id`	BIGINT AUTO_INCREMENT	NOT NULL	COMMENT '전신사진 고유 식별자',
	`member_id`	BIGINT	NOT NULL	COMMENT '회원 고유 식별자, FK',
	`image_key`	VARCHAR(512)	NOT NULL	COMMENT '객체 스토리지 이미지 저장 경로',
	`original_filename`	VARCHAR(255)	NOT NULL	COMMENT '업로드한 원본 파일명',
	`content_type`	VARCHAR(50)	NOT NULL	COMMENT '이미지 MIME 타입',
	`file_size`	BIGINT	NOT NULL	COMMENT '이미지 파일 크기(byte)',
	`is_active`	BOOLEAN	NOT NULL	DEFAULT TRUE	COMMENT '현재 가상피팅에 사용하는 사진 여부',
	`created_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP	COMMENT '사진 등록 일시',
	`deleted_at`	DATETIME	NULL	COMMENT '사진 삭제 일시'
);

CREATE TABLE `categories` (
	`category_id`	BIGINT AUTO_INCREMENT	NOT NULL	COMMENT '카테고리 고유 식별자, AUTO_INCREMENT',
	`parent_category_id`	BIGINT	NULL	COMMENT '상위 카테고리 ID, 1차 카테고리는 NULL',
	`category_name`	VARCHAR(50)	NOT NULL	COMMENT '카테고리 표시명',
	`category_code`	VARCHAR(50) UNIQUE	NOT NULL	COMMENT '카테고리 고유 식별 코드. UNIQUE'
);

CREATE TABLE `styles` (
	`style_id`	BIGINT AUTO_INCREMENT	NOT NULL	COMMENT '스타일 고유 식별자, AUTO_INCREMENT',
	`style_name`	VARCHAR(50) UNIQUE	NOT NULL	COMMENT '스타일 화면 표시명, UNIQUE',
	`style_code`	VARCHAR(50) UNIQUE	NOT NULL	COMMENT '스타일 고유 분류 코드, UNIQUE'
);

CREATE TABLE `products` (
	`product_id`	BIGINT AUTO_INCREMENT	NOT NULL	COMMENT '상품 고유 식별자, AUTO_INCREMENT',
	`category_id`	BIGINT	NOT NULL	COMMENT '카테고리 고유 식별자, FK',
	`style_id`	BIGINT	NOT NULL	COMMENT '스타일 고유 식별자, FK',
	`product_name`	VARCHAR(255)	NOT NULL	COMMENT '상품명',
	`price`	INT	NOT NULL	COMMENT '상품 판매 가격(원)',
	`description`	TEXT	NULL	COMMENT '상품 상세 설명',
	`image_url`	VARCHAR(2048)	NOT NULL	COMMENT '상품 이미지 URL',
	`fit`	VARCHAR(50)	NULL	COMMENT '상품 핏 특성',
	`length`	VARCHAR(50)	NULL	COMMENT '상품 기장 특성',
	`neckline`	VARCHAR(50)	NULL	COMMENT '상품 넥라인 특성',
	`material`	VARCHAR(255)	NULL	COMMENT '상품 소재 정보',
	`stock_quantity`	INT	NOT NULL	DEFAULT 0	COMMENT '상품 재고 수량',
	`status`	VARCHAR(20)	NOT NULL	DEFAULT 'ON_SALE'	COMMENT 'ON_SALE: 판매 중, OFF_SALE: 판매 중단',
	`created_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP	COMMENT '상품 등록 일시',
	`updated_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP	COMMENT '상품 최종 수정 일시'
);

CREATE TABLE `wishlists` (
	`member_id`	BIGINT	NOT NULL	COMMENT '회원 고유 식별자',
	`product_id`	BIGINT	NOT NULL	COMMENT '상품 고유 식별자',
	`created_at`	DATETIME	NOT NULL	DEFAULT CURRENT_TIMESTAMP	COMMENT '찜 상품 등록 일시'
);

ALTER TABLE `body_profiles` ADD CONSTRAINT `PK_BODY_PROFILES` PRIMARY KEY (
	`member_id`
);

ALTER TABLE `members` ADD CONSTRAINT `PK_MEMBERS` PRIMARY KEY (
	`member_id`
);

ALTER TABLE `member_images` ADD CONSTRAINT `PK_MEMBER_IMAGES` PRIMARY KEY (
	`image_id`
);

ALTER TABLE `categories` ADD CONSTRAINT `PK_CATEGORIES` PRIMARY KEY (
	`category_id`
);

ALTER TABLE `styles` ADD CONSTRAINT `PK_STYLES` PRIMARY KEY (
	`style_id`
);

ALTER TABLE `products` ADD CONSTRAINT `PK_PRODUCTS` PRIMARY KEY (
	`product_id`
);

ALTER TABLE `wishlists` ADD CONSTRAINT `PK_WISHLISTS` PRIMARY KEY (
	`member_id`,
	`product_id`
);

ALTER TABLE `body_profiles` ADD CONSTRAINT `FK_members_TO_body_profiles_1` FOREIGN KEY (
	`member_id`
)
REFERENCES `members` (
	`member_id`
);

ALTER TABLE `member_images` ADD CONSTRAINT `FK_members_TO_member_images_1` FOREIGN KEY (
	`member_id`
)
REFERENCES `members` (
	`member_id`
);

ALTER TABLE `categories` ADD CONSTRAINT `FK_categories_TO_categories_1` FOREIGN KEY (
	`parent_category_id`
)
REFERENCES `categories` (
	`category_id`
);

ALTER TABLE `products` ADD CONSTRAINT `FK_categories_TO_products_1` FOREIGN KEY (
	`category_id`
)
REFERENCES `categories` (
	`category_id`
);

ALTER TABLE `products` ADD CONSTRAINT `FK_styles_TO_products_1` FOREIGN KEY (
	`style_id`
)
REFERENCES `styles` (
	`style_id`
);

ALTER TABLE `wishlists` ADD CONSTRAINT `FK_members_TO_wishlists_1` FOREIGN KEY (
	`member_id`
)
REFERENCES `members` (
	`member_id`
);

ALTER TABLE `wishlists` ADD CONSTRAINT `FK_products_TO_wishlists_1` FOREIGN KEY (
	`product_id`
)
REFERENCES `products` (
	`product_id`
);

