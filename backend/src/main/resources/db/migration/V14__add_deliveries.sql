CREATE TABLE `deliveries` (
    `delivery_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '배송 고유 식별자',
    `order_id` BIGINT NOT NULL COMMENT '배송 대상 주문 고유 식별자',
    `carrier` VARCHAR(50) NULL COMMENT '택배사명',
    `tracking_number` VARCHAR(100) NULL COMMENT '운송장 번호',
    `delivery_status` VARCHAR(30) NOT NULL DEFAULT 'PREPARING' COMMENT '배송 상태',
    `shipped_at` DATETIME NULL COMMENT '상품 발송 일시',
    `delivered_at` DATETIME NULL COMMENT '배송 완료 일시',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '배송 정보 등록 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '배송 정보 최종 수정 일시',
    CONSTRAINT `pk_deliveries` PRIMARY KEY (`delivery_id`),
    CONSTRAINT `uq_deliveries_order` UNIQUE (`order_id`),
    CONSTRAINT `fk_deliveries_order` FOREIGN KEY (`order_id`)
        REFERENCES `orders` (`order_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `chk_deliveries_status` CHECK (`delivery_status` IN ('PREPARING', 'SHIPPING', 'DELIVERED')),
    CONSTRAINT `chk_deliveries_timestamp_order` CHECK (
        `shipped_at` IS NULL OR `delivered_at` IS NULL OR `delivered_at` >= `shipped_at`
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='주문별 배송 상태 및 운송 정보 관리';

-- 기존 결제 완료 및 배송 진행 주문을 배송 조회 대상에 포함합니다.
-- 과거 배송 시각은 원본 데이터가 없어 만들어내지 않으며 진행 상태만 보존합니다.
INSERT INTO `deliveries` (`order_id`, `delivery_status`)
SELECT o.`order_id`,
       CASE
           WHEN o.`order_status` = 'SHIPPING' THEN 'SHIPPING'
           WHEN o.`order_status` = 'DELIVERED' THEN 'DELIVERED'
           ELSE 'PREPARING'
       END
FROM `orders` o
WHERE o.`order_status` IN ('PAID', 'PREPARING', 'SHIPPING', 'DELIVERED')
  AND NOT EXISTS (
      SELECT 1 FROM `deliveries` d WHERE d.`order_id` = o.`order_id`
  );
