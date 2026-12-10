ALTER TABLE body_profiles
    ADD COLUMN analysis_request_id VARCHAR(36) NULL
        COMMENT 'AI 분석 요청 추적 UUID',
    ADD COLUMN hold_reason VARCHAR(50) NULL
        COMMENT '체형 판정 보류 사유',
    ADD COLUMN explanation_source VARCHAR(20) NULL
        COMMENT '분석 설명 생성 방식: GEMINI, TEMPLATE',
    ADD COLUMN fallback_reason VARCHAR(50) NULL
        COMMENT '기본 설명 사용 사유';