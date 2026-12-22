CREATE TABLE addresses (
  address_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '배송지 고유 식별자',
  member_id BIGINT NOT NULL COMMENT '회원 고유 식별자',
  address_name VARCHAR(50) NOT NULL COMMENT '배송지 별칭, 집 또는 회사 등',
  recipient_name VARCHAR(50) NOT NULL COMMENT '상품 수령인 이름',
  recipient_phone VARCHAR(20) NOT NULL COMMENT '상품 수령인 연락처',
  postal_code VARCHAR(10) NOT NULL COMMENT '배송지 우편번호',
  address VARCHAR(255) NOT NULL COMMENT '도로명 또는 지번 주소',
  address_detail VARCHAR(255) NULL COMMENT '동, 호수 등 상세 주소',
  is_default BOOLEAN NOT NULL DEFAULT FALSE COMMENT '기본 배송지 지정 여부',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '배송지 등록 일시',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '배송지 최종 수정 일시',
  PRIMARY KEY (address_id),
  INDEX idx_addresses_member_default (member_id, is_default),
  CONSTRAINT fk_addresses_member FOREIGN KEY (member_id)
    REFERENCES members (member_id)
    ON DELETE RESTRICT
    ON UPDATE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='회원별 배송지 및 기본 배송지 관리';
