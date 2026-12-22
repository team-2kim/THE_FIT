CREATE TABLE `order_cancellations` (
    `order_cancellation_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '주문 취소 고유 식별자',
    `order_id` BIGINT NOT NULL COMMENT '취소 대상 주문 고유 식별자',
    `payment_id` BIGINT NULL COMMENT '취소 대상 결제 고유 식별자',
    `cancellation_request_id` VARCHAR(100) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '회원 취소 요청 멱등 식별자',
    `pg_idempotency_key` VARCHAR(100) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '토스 취소 요청 멱등 식별자',
    `cancellation_type` VARCHAR(30) NOT NULL COMMENT '취소 유형, UNPAID 또는 PAID',
    `cancellation_reason` VARCHAR(200) NOT NULL COMMENT '회원이 입력한 취소 사유',
    `cancellation_status` VARCHAR(30) NOT NULL COMMENT '취소 처리 상태',
    `cancel_amount` INT NOT NULL COMMENT '취소 예정 금액',
    `previous_order_status` VARCHAR(30) NOT NULL COMMENT '취소 요청 직전 주문 상태',
    `pg_transaction_key` VARCHAR(200) COLLATE utf8mb4_0900_as_cs NULL COMMENT '토스 취소 거래 식별자',
    `failure_code` VARCHAR(100) NULL COMMENT '정제된 취소 실패 코드',
    `failure_message` VARCHAR(500) NULL COMMENT '정제된 취소 실패 안내',
    `reconciliation_attempts` INT NOT NULL DEFAULT 0 COMMENT '취소 결과 확인 시도 횟수',
    `requested_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '취소 요청 일시',
    `completed_at` DATETIME NULL COMMENT '취소 완료 일시',
    `failed_at` DATETIME NULL COMMENT '취소 실패 확정 일시',
    `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '취소 기록 생성 일시',
    `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '취소 기록 최종 수정 일시',
    CONSTRAINT `pk_order_cancellations` PRIMARY KEY (`order_cancellation_id`),
    CONSTRAINT `fk_order_cancellations_order` FOREIGN KEY (`order_id`)
        REFERENCES `orders` (`order_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `fk_order_cancellations_payment` FOREIGN KEY (`payment_id`)
        REFERENCES `payments` (`payment_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT `uq_order_cancellations_request` UNIQUE (`order_id`, `cancellation_request_id`),
    CONSTRAINT `uq_order_cancellations_pg_key` UNIQUE (`pg_idempotency_key`),
    CONSTRAINT `uq_order_cancellations_pg_transaction` UNIQUE (`pg_transaction_key`),
    CONSTRAINT `chk_order_cancellations_type` CHECK (`cancellation_type` IN ('UNPAID', 'PAID')),
    CONSTRAINT `chk_order_cancellations_status` CHECK (`cancellation_status` IN ('PROCESSING', 'COMPLETED', 'FAILED', 'UNKNOWN')),
    CONSTRAINT `chk_order_cancellations_amount` CHECK (`cancel_amount` >= 0),
    CONSTRAINT `chk_order_cancellations_attempts` CHECK (`reconciliation_attempts` >= 0),
    INDEX `idx_order_cancellations_order_created` (`order_id`, `created_at`, `order_cancellation_id`),
    INDEX `idx_order_cancellations_status_updated` (`cancellation_status`, `updated_at`, `order_cancellation_id`)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='회원 주문의 결제 취소 요청 및 처리 이력 관리';

ALTER TABLE `deliveries`
    DROP CHECK `chk_deliveries_status`,
    ADD CONSTRAINT `chk_deliveries_status`
        CHECK (`delivery_status` IN ('PREPARING', 'SHIPPING', 'DELIVERED', 'CANCELED'));
