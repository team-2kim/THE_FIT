# API 연동 초안 (미확정)

기본 prefix `/api`. JSON 요청/응답은 camelCase. 오류는 HTTP 4xx/5xx 및 `{ "message": "..." }` 가정. 204는 null 처리. 쿠키 기반 인증 가정(실제 JWT 또는 세션 방식 확정 필요). 아래는 프론트 구현의 계약이며 기존 백엔드 명세를 대체하지 않음.

| Method | Path | 입력 | 출력 |
|---|---|---|---|
| POST | /auth/signup | email,password,nickname,name?,phone? | Member |
| POST | /auth/login | email,password | Member |
| POST | /auth/logout | 없음 | 204 |
| GET | /members/me | 없음 | Member 또는 null |
| PATCH | /members/me | nickname,name,phone | Member |
| DELETE | /members/me | 없음 | 204 |
| GET | /categories | 없음 | Category[] |
| GET | /styles | 없음 | Style[] |
| GET | /products | q,categoryId,styleId,sort (new/low/high) | Product[] |
| GET | /products/{id} | 없음 | Product 또는 null |
| GET | /members/me/wishlists | 없음 | Product[] |
| PUT / DELETE | /members/me/wishlists/{id} | 없음 | 204 또는 Product[] |
| GET | /members/me/body-profile | 없음 | BodyProfile 또는 null |
| PUT | /members/me/body-profile | surveyVersion,surveyAnswers | BodyProfile |
| GET | /members/me/images/active | 없음 | MemberImage 또는 null |
| POST | /members/me/images | multipart file | MemberImage |
| DELETE | /members/me/images/active | 없음 | 204 |
| GET | /admin/products | 없음 | Product[] |
| POST / PUT | /admin/products[/{id}] | Product 편집 필드 | Product |
| PATCH | /admin/products/{id} | status: OFF_SALE | 204 또는 Product |

Member: memberId,email,nickname,name,phone,role,status. password 반환 금지.
Category: categoryId,parentCategoryId,categoryName,categoryCode.
Style: styleId,styleName,styleCode.
Product: productId,categoryId,styleId,productName,price,description,imageUrl,fit,length,neckline,material,stockQuantity,status,createdAt,updatedAt.
BodyProfile: memberId,surveyVersion,surveyAnswers,bodyType,bodyTags,typeScores,analysisText,classificationVersion,analysisStatus,analyzedAt,createdAt,updatedAt. JSON 내부 구조는 AI 계약 확정 필요.
MemberImage: imageId,memberId,imageKey,originalFilename,contentType,fileSize,isActive,createdAt,deletedAt 및 화면 접근용 imageUrl(응답 전용).

목록은 현재 소량 MVP용 배열 가정. 서버 페이지네이션 추가 시 API 모듈 및 목록 화면 수정 필요. 서버 권한, 로그인, 파일 검증, 중복/상태 정합성 및 AI 분석 재요청 동시성 제어 필수. POST 요청 자동 재시도 없음.
