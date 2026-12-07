> v2 수정본: 아래의 기존 MVP 1 범위 설명에 더해 문서 하단의 후속 MVP 화면이 추가되었습니다.

# THE FIT — MVP 1 Frontend

최신 `FIT ME (1).sql`을 데이터 기준으로, `THE_FIT_Integrated(2).html`의 흑백 에디토리얼 스타일과 상품 이미지/샘플 상품을 재사용한 Vue 3 프로젝트.

## 실행

Node.js 22 권장. 프로젝트 루트의 `frontend` 폴더로 이 디렉터리를 배치한 다음 실행.

```bash
npm install
npm run dev
```

터미널에 표시된 localhost 주소(기본 5173)로 접속. `npm run build`로 배포용 dist 생성, `npm test`로 기본 도메인 로직 테스트 실행.

기본값은 Mock 모드. 로그인 페이지의 일반 회원/관리자 체험 버튼으로 접근 가능. 테스트 계정 이메일은 `fit@example.com`, `admin@example.com`. 비밀번호 검증은 하지 않으며 실제 비밀번호, 실명, 연락처, 사진을 사용하지 않는 것을 권장. 회원정보/설문/찜/상품과 사진 메타데이터는 localStorage에 저장, 로그인 상태는 sessionStorage에 저장. 사진 원본은 메모리의 object URL로만 표시되므로 새로고침 후 다시 업로드 필요. 초기화는 브라우저 사이트 데이터에서 `the-fit-mvp1-v1` 제거 후 새로고침.

## 구조

- `src/views`: 페이지별 Vue SFC
- `src/components`: 공통 헤더용 제목 및 상품 카드
- `src/router.js`: Vue Router, `App.vue`에서 데모 접근 제어
- `src/store.js`: Pinia 공유 상태
- `src/api/index.js`: API 호출 경계, Mock/실제 API 분기
- `src/api/mock.js`: 브라우저 데모 데이터 처리
- `src/mocks`: 상품/카테고리/스타일/설문 예시
- `src/assets/style.css`: 기존 목업 CSS 재사용 (후속 범위 CSS 일부 포함)
- `public/images`: 첨부 HTML 내장 이미지 추출

## ERD 반영 및 미확정 항목

- 7개 테이블 기준. DB snake_case, 프론트/제안 API camelCase.
- members: 필수 email/password/nickname, 선택 name/phone. USER/ADMIN, ACTIVE/WITHDRAWN. 서버 응답에 비밀번호 해시 포함 금지.
- body_profiles: 회원별 1개, 7문항 JSON 및 PENDING/PROCESSING/COMPLETED/INCONCLUSIVE/FAILED. HTML 원본의 6문항 + 임시 7번째 문항. 모든 문항의 ID, 응답 코드, 순서, 버전, 배점 규칙은 AI 담당자와 확정 필요. Mock 결과는 임의 분류를 수행하지 않고 상태별 고정 샘플을 표시.
- member_images: imageKey와 화면용 imageUrl 구분. 현재 사진 1개 사용. 서버에서 이미지 접근 권한 및 활성 사진 일관성 보장 필요. 실제 업로드는 multipart/form-data 제안.
- products: categoryId/styleId, price, stockQuantity, imageUrl, fit/length/neckline/material, ON_SALE/OFF_SALE. 품절은 재고 0으로 표현. 삭제 UI는 FK 보존을 위해 판매 중단 처리. 관리자 상품 이미지 입력은 URL 방식.
- categories: parentCategoryId 표현 가능. 샘플은 루트만 제공. 상위 카테고리의 하위 포함 조회 정책 미확정(현재 정확한 ID 기준).
- wishlists: 회원별 상품 ID 중복 방지. 피팅룸에서 같은 카테고리 1개 선택은 임시 UX 규칙.
- 가상피팅 화면은 원본사진/찜 상품 선택까지만 구현. 실제 합성/저장/비교 및 장바구니/주문/결제/배송은 제외.
- 회원가입 후 설문 이동, 사진 등록은 별도 화면. 온보딩 강제 여부는 미확정.
- API 경로, 쿠키 세션 인증 가정, 응답 형태는 제안이며 실제 명세와 다를 수 있음. JWT 사용 시 인증 헤더 및 토큰 처리 구현 필요. 데모 접근 제어는 보안 기능이 아니며 백엔드에서 반드시 검증.
- 원본 SQL은 수정하지 않음. MySQL 적용 전 문자열 DEFAULT PENDING/USER/ACTIVE 따옴표 및 body_profiles.member_id AUTO_INCREMENT 코멘트 확인 권장.

## API 연동

`.env.example`을 `.env.local`로 복사하고 `VITE_USE_MOCK=false` 설정. 개발 프록시 기본 대상은 localhost:8080. API 계약은 `src/api/index.js` 및 `API-CONTRACT.md` 참고. 실제 백엔드와 연동된 것은 아니며 응답 래퍼, 상태 코드 및 인증 방식 확정 후 수정 필요.

## 검증

Node 내장 테스트 3개 통과 및 JS/SFC script 구문 검사 수행. 실행 환경의 npm registry DNS 오류로 의존성 설치와 Vite 빌드, 브라우저 E2E/시각 검증은 미수행. 로컬에서 npm install → npm run build → npm run dev로 확인 필요.

## v2 — 통합 HTML 복원 및 후속 MVP 미리보기

- 홈의 `AI 피팅 시작` 배너를 원본 문구 및 구조로 복원. `/fitting` 진입 시 비로그인 사용자는 로그인 후 복귀.
- 피팅룸에서 찜 검색/카테고리/선택, 전신사진, 처리 화면, 실패·시간 초과·일부 완료·한도 상태 예시, 결과·리포트, 코디 보관 및 비교 제공. 샘플 모델 사진은 실제 합성 결과가 아님.
- 상품 상세에서 장바구니, 주문서, 테스트 결제, 주문 내역, 관리자 주문 관리로 이동 가능.
- 비밀번호 찾기/재설정 화면, 탈퇴 완료, 403 화면 추가. 비밀번호 변경·메일 발송 없음.
- 후속 기능은 `src/previewStore.js`의 계정별 메모리 상태에만 저장. 새로고침 시 사라짐. 기존 ERD의 7개 테이블용 API와 분리했으며 실제 서버 모드에서 후속 Mock 경로 제한. 결제/배송/가상피팅/리포트는 실제 서비스가 아님. 테스트용 정보 및 샘플 이미지만 사용 권장.
- `is_featured` 미사용, 홈 상품은 조회 결과 최대 5개 표시. 원본 HTML에 있는 일부 상태, 모달, 세부 정책, 시각적 디테일은 완전히 일치하지 않음. 설문 7번째 문항 및 응답 코드, AI API/인증/후속 ERD는 팀 합의 후 교체 필요.

### 수정본 실행 및 확인

기존 frontend를 백업한 후 이 폴더 내용으로 교체. 기존 backend/crawler/infra 및 루트 Git 파일은 유지.

```sh
cd frontend
npm install
npm test
npm run build
npm run dev
```

1. 홈 배너 → AI 피팅 시작 → 일반 회원 체험 → 피팅룸.
2. 전신사진 등록/샘플 사진으로 체험 → 찜 상품 선택 → AI 가상피팅 실행 → 생성 중 → 샘플 결과.
3. 리포트 → 코디 저장 → 다시 피팅 → 두 결과 비교.
4. 상품 상세 → 장바구니 → 주문서 → 모의 결제 → 주문 상세 → 로그아웃 후 관리자 체험 → 관리자 주문 관리.

검증: Node 내장 테스트 7건, JS 및 Vue script setup 구문 검사. npm 레지스트리 DNS 연결 불가로 Vite 빌드 및 실제 브라우저 렌더링은 미검증. 로컬에서 빌드와 UI 흐름을 반드시 확인할 것.
