CREATE TABLE payments (
    payment_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '결제 고유 식별자',
    order_id BIGINT NOT NULL COMMENT '주문 고유 식별자',
    payment_request_id VARCHAR(100) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '결제 요청 멱등 식별자',
    pg_order_id VARCHAR(64) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '결제 대행사 결제 시도 주문 식별자',
    payment_provider VARCHAR(30) NOT NULL COMMENT '결제 대행사 코드',
    payment_key VARCHAR(200) COLLATE utf8mb4_0900_as_cs NULL COMMENT '결제 대행사 승인 식별자',
    payment_method VARCHAR(50) NULL COMMENT '결제 수단',
    amount INT NOT NULL COMMENT '결제 요청 금액',
    payment_status VARCHAR(30) NOT NULL DEFAULT 'READY' COMMENT '결제 상태',
    failure_code VARCHAR(100) NULL COMMENT '결제 실패 코드',
    failure_message VARCHAR(500) NULL COMMENT '결제 실패 안내',
    requested_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '결제 요청 일시',
    approved_at DATETIME NULL COMMENT '결제 승인 일시',
    failed_at DATETIME NULL COMMENT '결제 실패 일시',
    canceled_at DATETIME NULL COMMENT '결제 취소 일시',
    reconciliation_attempts INT NOT NULL DEFAULT 0 COMMENT '결제 결과 확인 시도 횟수',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '결제 정보 최종 수정 일시',
    PRIMARY KEY (payment_id),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id)
        REFERENCES orders (order_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uq_payments_request_id UNIQUE (payment_request_id),
    CONSTRAINT uq_payments_pg_order_id UNIQUE (pg_order_id),
    CONSTRAINT uq_payments_provider_key UNIQUE (payment_provider, payment_key),
    INDEX idx_payments_order_status_id (order_id, payment_status, payment_id),
    INDEX idx_payments_status_updated_id (payment_status, updated_at, payment_id),
    CONSTRAINT chk_payments_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payments_reconciliation_attempts CHECK (reconciliation_attempts >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='주문별 결제 시도 및 결제 승인·실패 정보 관리';
