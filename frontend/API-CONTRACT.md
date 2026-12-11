# Spring API 계약

프론트 구현은 `backend/src/main/java/com/theFit/domain`의 현재 컨트롤러와 DTO를 기준으로 합니다. JSON 응답은 `{ success, data, error }` 래퍼이며, 오류 메시지는 `error.message`에서 읽습니다. `204` 또는 `ApiResponse<Void>` 응답은 `null`로 처리합니다.

| Method | Path | 입력 | 응답 |
|---|---|---|---|
| POST | `/api/auth/signup` | `email,password,nickname,name?,phone?` | `MemberResponse` |
| GET | `/api/auth/email-availability?email=` | 이메일 query | `EmailAvailabilityResponse` |
| POST | `/api/auth/login` | `email,password` | `accessToken,tokenType,expiresIn,member` |
| POST | `/api/auth/logout` | Bearer token | void |
| GET | `/api/members/me` | Bearer token | `MemberResponse` |
| PATCH | `/api/members/me` | `nickname,name,phone` | `MemberResponse` |
| PATCH | `/api/members/me/password` | `currentPassword,newPassword` | void |
| DELETE | `/api/members/me` | `{ password }` | void |
| GET | `/api/categories` | 없음 | `CategoryResponse[]` |
| GET | `/api/styles` | 없음 | `StyleResponse[]` |
| GET | `/api/products` | `q,categoryId,styleId,sort,page,size` | `ProductResponse[]` |
| GET | `/api/products/{productId}` | 없음 | `ProductDetailResponse` |
| GET | `/api/members/me/body-profile` | Bearer token | `BodyProfileResponse` |
| PUT | `/api/members/me/body-profile` | `surveyVersion,surveyAnswers` | `BodyProfileResponse` |
| POST | `/api/members/me/body-profile/analysis` | Bearer token | `BodyProfileResponse` |
| GET | `/api/members/me/images/active` | Bearer token | `MemberImageResponse` |
| GET | `/api/members/me/images/active/content` | Bearer token | image bytes |
| POST | `/api/members/me/images` | multipart field `file` | `MemberImageResponse` |
| DELETE | `/api/members/me/images/active` | Bearer token | void |

로그인 시 받은 access token은 `sessionStorage`에 보관하고 보호 요청에 `Authorization: Bearer <token>`으로 전송합니다. 로그아웃, 비밀번호 변경, 탈퇴 또는 401 응답에서는 토큰을 제거합니다. Vite 개발 서버는 `/api` 요청을 `http://localhost:8080`으로 프록시합니다.

설문 응답은 백엔드가 검증하는 `Q1`~`Q7` 키와 각 문항의 enum 값을 보냅니다. 상품 조회의 정렬 값은 `new`, `low`, `high`이며 페이지 크기는 백엔드 상한인 100 이내입니다.

찜, 관리자 상품 편집, 주문/결제, 가상피팅 및 비밀번호 재설정 API는 현재 백엔드에 없으며 목업 모드에서만 제공합니다. 사진 content 경로는 JSON 래퍼 없이 이미지 바이트를 반환합니다.
