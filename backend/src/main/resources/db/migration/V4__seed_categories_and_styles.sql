INSERT INTO categories (parent_category_id, category_name, category_code)
VALUES
    (NULL, '상의', 'TOP'),
    (NULL, '아우터', 'OUTER'),
    (NULL, '바지', 'BOTTOM'),
    (NULL, '원피스/스커트', 'DRESS_SKIRT'),
    (NULL, '신발', 'SHOES')
ON DUPLICATE KEY UPDATE category_id = categories.category_id;

INSERT INTO categories (parent_category_id, category_name, category_code)
SELECT parent.category_id, child.category_name, child.category_code
FROM (
    SELECT 'TOP' AS parent_code, '티셔츠' AS category_name, 'T_SHIRT' AS category_code
    UNION ALL SELECT 'TOP', '셔츠/블라우스', 'SHIRT_BLOUSE'
    UNION ALL SELECT 'TOP', '니트/스웨터', 'KNIT_SWEATER'
    UNION ALL SELECT 'TOP', '맨투맨/후드', 'SWEATSHIRT_HOODIE'
    UNION ALL SELECT 'OUTER', '재킷/점퍼', 'JACKET_JUMPER'
    UNION ALL SELECT 'OUTER', '코트', 'COAT'
    UNION ALL SELECT 'OUTER', '패딩', 'PADDED_OUTER'
    UNION ALL SELECT 'OUTER', '카디건', 'CARDIGAN'
    UNION ALL SELECT 'BOTTOM', '데님', 'DENIM'
    UNION ALL SELECT 'BOTTOM', '슬랙스', 'SLACKS'
    UNION ALL SELECT 'BOTTOM', '코튼 팬츠', 'COTTON_PANTS'
    UNION ALL SELECT 'BOTTOM', '트레이닝 팬츠', 'TRAINING_PANTS'
    UNION ALL SELECT 'BOTTOM', '쇼츠', 'SHORTS'
    UNION ALL SELECT 'DRESS_SKIRT', '원피스', 'DRESS'
    UNION ALL SELECT 'DRESS_SKIRT', '스커트', 'SKIRT'
    UNION ALL SELECT 'SHOES', '스니커즈', 'SNEAKERS'
    UNION ALL SELECT 'SHOES', '구두/로퍼', 'DRESS_SHOES_LOAFERS'
    UNION ALL SELECT 'SHOES', '부츠', 'BOOTS'
    UNION ALL SELECT 'SHOES', '샌들/슬리퍼', 'SANDALS_SLIPPERS'
) AS child
JOIN categories AS parent ON parent.category_code = child.parent_code
WHERE parent.parent_category_id IS NULL
ON DUPLICATE KEY UPDATE category_id = categories.category_id;

INSERT INTO styles (style_name, style_code)
VALUES
    ('베이직/미니멀', 'BASIC_MINIMAL'),
    ('캐주얼', 'CASUAL'),
    ('스트리트', 'STREET'),
    ('클래식/포멀', 'CLASSIC_FORMAL'),
    ('스포티', 'SPORTY'),
    ('페미닌', 'FEMININE')
ON DUPLICATE KEY UPDATE style_id = styles.style_id;
