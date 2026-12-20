ALTER TABLE virtual_fittings
    MODIFY image_id BIGINT NULL COMMENT '피팅에 사용한 회원 전신사진 식별자',
    ADD COLUMN sample_body_type VARCHAR(20) NULL COMMENT '피팅에 사용한 샘플 모델 체형' AFTER image_id,
    ADD CONSTRAINT chk_fittings_image_source CHECK (
        (image_id IS NOT NULL AND sample_body_type IS NULL)
        OR (image_id IS NULL AND sample_body_type IS NOT NULL
            AND sample_body_type IN ('STRAIGHT', 'WAVE', 'NATURAL'))
    );
