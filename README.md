# THE FIT
AI 퍼스널 체형 분석 기반 가상 피팅 쇼핑몰

THE FIT은 사용자의 체형 정보와 전신사진을 활용하여 개인 맞춤형 가상 피팅과 스타일링 분석을 제공하는 AI 패션 커머스 서비스입니다.

체형 설문을 통해 자신의 체형 유형을 확인하고, 관심 있는 상품을 조합하여 가상으로 착용해 볼 수 있습니다. AI 스타일링 리포트를 통해 코디가 어울리는 이유와 스타일링 팁을 확인하고, 마음에 드는 착장을 저장하거나 장바구니에 담아 구매할 수 있습니다.

이 저장소는 THE FIT의 프론트엔드, 백엔드 및 인프라를 관리합니다. 체형 분석, 가상 피팅 이미지 생성, 어울림 분석을 담당하는 AI 서버는 [THE_FIT_AI](https://github.com/team-2kim/THE_FIT_AI) 저장소에서 관리합니다.

## 주요 기능

### 회원 및 인증

- 회원가입, 로그인, 로그아웃 및 회원 탈퇴를 지원합니다.
- JWT 기반 인증과 Redis를 활용하여 활성 토큰을 관리합니다.
- 회원정보 조회 및 수정, 전신사진 등록·변경·삭제 기능을 제공합니다.
- 배송지를 등록·수정·삭제하고 기본 배송지를 설정할 수 있습니다.
- 카카오 우편번호 서비스를 활용하여 배송지 주소를 검색할 수 있습니다.

### 체형 분석

- 14개 문항으로 구성된 체형 설문을 통해 사용자의 체형 정보를 수집합니다.
- AI 서버와 연동하여 스트레이트(`STRAIGHT`), 웨이브(`WAVE`), 내추럴(`NATURAL`) 유형에 대한 분석 결과를 제공합니다.
- 분석 결과에 따라 대표 유형, 추천 유형 또는 후보 유형을 표시합니다.
- 사용자가 선택한 피팅 유형을 저장하고 가상 피팅 및 스타일링 분석에 활용합니다.

### 상품 탐색

- 카테고리 및 스타일별 상품 조회와 키워드 검색을 지원합니다.
- 페이지네이션 기반 무한스크롤을 제공하며, 상품 상세 화면에서 이전 목록으로 돌아올 때 탐색 상태를 복원합니다.
- 상품 상세 정보와 이미지, 사이즈별 옵션 및 재고를 확인할 수 있습니다.
- 활성화된 상품 옵션의 재고를 기준으로 품절 여부를 판단합니다.
- AWS S3 Presigned URL을 활용하여 상품 이미지를 제공합니다.

### 찜 및 피팅룸

- 관심 있는 상품을 찜 목록에 추가하거나 삭제할 수 있습니다.
- 찜한 상품을 피팅룸에서 선택하여 원하는 착장을 구성할 수 있습니다.
- 동일한 착용 부위의 상품을 선택하면 기존 상품을 자동으로 교체합니다.
- 선택한 상품 조합을 기반으로 가상 피팅을 요청할 수 있습니다.

### AI 가상 피팅

- 사용자의 전신사진과 선택한 상품 이미지를 AI 서버에 전달하여 가상 피팅 이미지를 생성합니다.
- 이미지 생성 작업을 비동기로 처리하고 요청 상태 및 생성 결과를 조회합니다.
- 동일 사용자의 중복 피팅 요청을 방지하고 동시 처리 작업 수를 제한합니다.
- 생성된 피팅 결과를 저장하고 착장 보관함에서 관리할 수 있습니다.

### AI 스타일링 리포트

- 가상 피팅 결과 이미지, 상품 정보 및 체형 프로필을 기반으로 AI 어울림 분석을 요청합니다.
- 코디 요약, 상품별 어울리는 이유, 디자인 요소, 스타일링 팁 및 대안 코디를 제공합니다.
- 스타일링 리포트 생성 작업을 비동기로 처리합니다.
- 기존에 생성된 리포트를 재사용하여 중복 분석 요청을 방지합니다.

### 장바구니

- 상품 옵션별 장바구니 등록, 목록 조회, 수량 변경 및 삭제를 지원합니다.
- 동일한 상품 옵션을 추가하면 기존 장바구니 수량에 합산합니다.
- 가상 피팅 결과 및 착장 보관함에서 여러 상품을 선택하여 장바구니에 한 번에 담을 수 있습니다.
- 상품의 판매 상태와 옵션별 재고를 검증하고 구매 가능한 수량을 확인합니다.
- 장바구니에 담긴 상품의 총수량과 주문 예상 금액을 제공합니다.

### 주문 및 재고 관리

- 상품 상세 페이지의 바로 구매(`DIRECT`)와 장바구니 선택 주문(`CART`)을 지원합니다.
- 주문서 미리보기를 통해 구매 상품, 수량 및 결제 예정 금액을 확인할 수 있습니다.
- 서버에서 상품 가격과 재고를 다시 검증하여 최종 주문 금액을 계산합니다.
- 주문 생성 시 상품 옵션별 재고를 확보하고 주문 당시 상품 및 배송지 정보를 저장합니다.
- 동일한 주문 요청의 중복 생성을 방지하고 네트워크 오류 발생 시 기존 주문을 조회하여 복구합니다.
- 결제 대기 시간이 만료된 주문을 자동으로 처리하고 확보한 재고를 복구합니다.

### 결제

- 토스페이먼츠 테스트 환경에서 PC 직접 결제 및 모바일 QR 결제를 지원합니다.
- Redis 기반 일회용 QR 토큰과 주문 전용 모바일 세션을 활용하여 PC에서 생성한 주문을 모바일에서 결제할 수 있습니다.
- 서버에서 주문번호, 결제 금액, 통화 및 결제 상태를 검증한 후 결제 승인 결과를 반영합니다.
- 결제 요청의 멱등성을 관리하여 중복 승인을 방지합니다.
- 결제 결과가 불명확한 경우 토스페이먼츠의 거래 내역과 내부 결제 데이터를 대조하여 상태를 복구합니다.
- 결제 실패가 확정되면 주문 상태를 변경하고 재고를 복구합니다.

### 주문 내역 및 배송 관리

- 회원별 주문 내역과 주문 상세 정보를 조회할 수 있습니다.
- 주문 상태 및 기간별 필터링과 페이지네이션을 지원합니다.
- 결제 완료 시 주문별 배송 정보를 자동으로 생성합니다.
- 주문 상품, 결제 정보, 배송지 및 배송 현황을 확인할 수 있습니다.

### 주문 취소

- 배송 시작 전 주문에 대한 전체 취소를 지원합니다.
- 미결제 주문은 즉시 취소하고 확보한 재고를 복구합니다.
- 결제 완료 주문은 토스페이먼츠 전액 취소 결과를 확인한 후 주문·결제·배송 상태를 변경합니다.
- 중복 취소 요청을 방지하고 취소 이력 및 처리 결과를 관리합니다.

### 마이페이지

- 회원정보, 체형 프로필 및 전신사진을 관리할 수 있습니다.
- 찜 상품과 착장 보관함을 통해 관심 상품 및 저장한 가상 피팅 결과를 확인할 수 있습니다.
- 저장한 착장의 스타일링 리포트를 다시 조회할 수 있습니다.
- 배송지 관리, 주문 내역 조회, 배송 현황 확인 및 주문 취소를 지원합니다.

## 기술 스택

| 구분 | 기술 |
| --- | --- |
| Frontend | Vue.js, JavaScript, Vite |
| Backend | Java 21, Spring Boot, MyBatis, Maven |
| Database | MySQL, Redis |
| Database Migration | Flyway |
| Authentication | JWT |
| Storage | AWS S3 |
| API Documentation | Swagger, OpenAPI |
| Payment | Toss Payments SDK v2, Core API |
| Infrastructure | AWS EC2, Docker, Docker Compose, Nginx |
| HTTPS | Let's Encrypt, Certbot |
| External API | THE FIT AI API, 카카오 우편번호 서비스 |

## 시스템 구성

```mermaid
flowchart TD
    User[사용자] --> Nginx[Nginx]
    Nginx --> Frontend[Vue.js]
    Nginx --> Backend[Spring Boot]

    Backend --> MySQL[(MySQL)]
    Backend --> Redis[(Redis)]
    Backend --> S3[AWS S3]
    Backend --> AI[THE FIT AI Server]
    Backend --> Toss[Toss Payments]

    AI --> Gemini[Gemini API]
```

- Nginx에서 프론트엔드 정적 파일을 제공하고 백엔드 API 요청을 리버스 프록시로 전달합니다.
- Spring Boot에서 회원 인증, 상품, 피팅, 주문 및 결제 관련 비즈니스 로직을 처리합니다.
- MySQL에서 회원, 상품, 체형 분석, 피팅 결과, 주문 및 결제 데이터를 관리합니다.
- Redis에서 활성 인증 토큰과 모바일 QR 결제 관련 데이터를 관리합니다.
- AWS S3에서 상품 이미지, 회원 전신사진 및 가상 피팅 결과 이미지를 관리합니다.
- 별도의 AI 서버에서 체형 분석, 가상 피팅 이미지 생성 및 스타일링 분석을 수행합니다.

## 주요 설계 사항

### JWT 및 Redis 기반 인증 관리

JWT를 활용하여 회원을 인증하고 Redis에서 활성 토큰을 관리합니다. 로그아웃 시 활성 토큰을 제거하여 JWT의 유효기간이 남아 있더라도 해당 토큰을 더 이상 사용할 수 없도록 처리합니다.

### AI 요청 비동기 처리

가상 피팅 이미지 및 스타일링 리포트 생성에 소요되는 시간을 고려하여 AI 요청을 비동기로 처리합니다.

- 작업 요청과 결과 조회 API 분리
- 스레드 풀 및 대기열 크기 제한
- 동일 요청의 중복 실행 방지
- 작업 상태 및 실패 결과 관리

### 상품 옵션별 재고 관리

상품과 상품 옵션을 분리하여 사이즈별 재고를 독립적으로 관리합니다.

장바구니 등록 단계에서는 재고를 검증하고, 주문 생성 단계에서 실제 재고를 차감합니다. 주문 만료, 결제 실패 및 주문 취소 시 확보한 재고를 복구합니다.

### 데이터베이스 동시성 제어

장바구니 일괄 등록 과정에서 발생한 MySQL 데드락을 분석하고 상품 및 상품 옵션의 잠금 획득 순서를 통일했습니다.

- 상품과 상품 옵션의 잠금 조회 쿼리 분리
- 단일 등록, 일괄 등록 및 수량 변경의 잠금 순서 통일
- 일괄 등록 실패 시 전체 트랜잭션 롤백
- 동시 주문 시 상품 옵션 행 잠금을 통한 초과 판매 방지

### 주문 및 결제 멱등성

네트워크 오류와 사용자 중복 요청으로 동일한 주문이나 결제가 여러 번 처리되는 상황을 방지하기 위해 요청 식별자와 데이터베이스 UNIQUE 제약조건을 활용합니다.

- 주문 요청 식별자 기반 중복 주문 방지 및 기존 주문 복구
- 결제 요청 멱등키를 활용한 중복 승인 방지
- 주문 취소 요청 식별자를 활용한 중복 취소 방지

### 결제 결과 대사 및 데이터 복구

외부 결제 API 호출과 데이터베이스 트랜잭션을 분리하고, 결제 승인 결과를 즉시 확정할 수 없는 경우 결제 결과 대사(Reconciliation)를 수행합니다.

토스페이먼츠의 실제 거래 상태를 조회하여 내부 데이터와 비교하고, 확인된 결과에 따라 주문 상태, 결제 상태 및 재고를 처리합니다.

### QR 결제 세션 관리

PC에서 생성한 주문을 모바일에서 결제할 수 있도록 일회용 QR 토큰과 주문 전용 모바일 세션을 사용합니다.

- 난수 기반 일회용 QR 토큰 발급
- 토큰 해시값의 Redis 저장 및 유효시간 관리
- Lua Script를 활용한 토큰 재사용 방지
- HttpOnly Cookie 기반 모바일 결제 세션 관리
- PC 회원 인증과 모바일 주문 결제 인증 분리

## 주요 API

### 체형 분석 및 가상 피팅

| Method | Endpoint | 설명 |
| --- | --- | --- |
| GET | `/api/members/me/body-profile` | 체형 프로필 조회 |
| POST | `/api/members/me/body-profile/analysis` | 체형 분석 요청 |
| PUT | `/api/members/me/body-profile/fitting-type` | 피팅 유형 선택 |
| POST | `/api/virtual-fittings` | 가상 피팅 생성 요청 |
| GET | `/api/virtual-fittings/{fittingId}` | 가상 피팅 상태 및 결과 조회 |
| POST | `/api/virtual-fittings/{fittingId}/styling-report` | 스타일링 리포트 생성 요청 |
| GET | `/api/virtual-fittings/{fittingId}/styling-report` | 스타일링 리포트 조회 |

### 상품 및 장바구니

| Method | Endpoint | 설명 |
| --- | --- | --- |
| GET | `/api/products` | 상품 목록 조회 |
| GET | `/api/products/{productId}` | 상품 상세 조회 |
| GET | `/api/cart/items` | 장바구니 조회 |
| POST | `/api/cart/items` | 장바구니 상품 등록 |
| POST | `/api/cart/items/batch` | 착장 상품 일괄 등록 |
| PATCH | `/api/cart/items/{cartItemId}` | 장바구니 수량 변경 |
| DELETE | `/api/cart/items/{cartItemId}` | 장바구니 상품 삭제 |
| DELETE | `/api/cart/items` | 장바구니 전체 삭제 |

### 주문 및 취소

| Method | Endpoint | 설명 |
| --- | --- | --- |
| POST | `/api/orders/preview` | 주문서 미리보기 |
| POST | `/api/orders` | 주문 생성 |
| GET | `/api/orders` | 주문 내역 조회 |
| GET | `/api/orders/{orderNumber}` | 주문 상세 조회 |
| GET | `/api/orders/{orderNumber}/status` | 주문 상태 조회 |
| GET | `/api/orders/requests/{orderRequestId}` | 기존 주문 복구 |
| POST | `/api/orders/{orderNumber}/cancel` | 주문 전체 취소 |
| GET | `/api/orders/{orderNumber}/cancellation` | 주문 취소 결과 조회 |

### 결제

| Method | Endpoint | 설명 |
| --- | --- | --- |
| POST | `/api/payments/prepare` | 결제 준비 |
| POST | `/api/payments/confirm` | 결제 승인 |
| POST | `/api/payments/qr` | QR 결제 토큰 발급 |
| POST | `/api/payments/qr/exchange` | 모바일 결제 세션 발급 |
| GET | `/api/payments/mobile` | 모바일 결제 정보 조회 |
| GET | `/api/payments/mobile/status` | 모바일 결제 상태 조회 |

## 로컬 실행

### 1. 개발 환경 준비

| 항목 | 요구사항 |
| --- | --- |
| Java | JDK 21 |
| Build Tool | Maven Wrapper |
| Frontend | Node.js, npm |
| Container | Docker, Docker Compose |
| Database | MySQL, Redis |

### 2. 저장소 복제 및 환경변수 파일 준비

```bash
git clone https://github.com/team-2kim/THE_FIT.git
cd THE_FIT

cp infra/.env.example infra/.env
cp frontend/.env.example frontend/.env
```

각 환경변수 파일에 로컬 실행에 필요한 값을 설정합니다.

| 파일 | 주요 설정 |
| --- | --- |
| `infra/.env` | MySQL, Redis, JWT, AWS S3, AI API, 토스페이먼츠 설정 |
| `frontend/.env` | API 기본 경로, Mock 사용 여부, 토스페이먼츠 클라이언트 키 |

AI 기능을 사용하려면 별도의 AI 서버 주소와 서비스 인증 토큰을 설정해야 합니다.

상품 이미지 및 회원 이미지 기능은 AWS S3 환경 설정이 필요하며, 결제 기능은 토스페이먼츠 테스트 키를 사용합니다.

### 3. MySQL 및 Redis 실행

저장소 루트에서 다음 명령어를 실행합니다.

```bash
cd infra

docker compose up -d
docker compose ps
```

데이터베이스 스키마는 백엔드 실행 시 Flyway를 통해 관리합니다.

로컬 데이터베이스 및 인프라 환경에 대한 자세한 내용은 [인프라 환경 구성 문서](./infra/README.md)를 참고합니다.

### 4. 백엔드 실행

새 터미널에서 저장소 루트를 기준으로 실행합니다.

**macOS / Linux**

```bash
cd backend
./mvnw spring-boot:run
```

**Windows PowerShell**

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

백엔드 기본 주소는 `http://localhost:8080`입니다.

### 5. 프론트엔드 실행

새 터미널에서 저장소 루트를 기준으로 실행합니다.

```bash
cd frontend

npm install
npm run dev
```

프론트엔드의 기본 개발 서버 주소는 `http://localhost:5173`입니다.

Vite 개발 서버는 `/api` 요청을 `http://localhost:8080`으로 전달합니다.

### 6. 테스트

**백엔드**

```bash
cd backend
./mvnw test
```

**프론트엔드**

```bash
cd frontend
npm test
```

**프론트엔드 빌드**

```bash
cd frontend
npm run build
```

## 저장소 구성

```text
THE_FIT/
├── backend/                     # Spring Boot 백엔드
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/theFit/
│   │   │   │   ├── domain/     # 도메인별 비즈니스 로직
│   │   │   │   └── global/     # 공통 설정, 인증 및 예외 처리
│   │   │   └── resources/
│   │   │       ├── db/migration/ # Flyway 마이그레이션
│   │   │       └── mapper/      # MyBatis SQL Mapper
│   │   └── test/                # 백엔드 테스트
│   └── pom.xml
├── frontend/                    # Vue.js 프론트엔드
│   ├── src/
│   │   ├── api/                 # 백엔드 API 연동
│   │   ├── assets/              # 이미지 및 스타일
│   │   ├── components/          # 공통 UI 컴포넌트
│   │   └── router.js            # 페이지 라우팅
│   └── package.json
├── infra/                       # 인프라 및 배포 환경
│   ├── compose.yaml             # 로컬 개발 환경
│   ├── compose.prod.yaml        # 운영 환경
│   ├── compose.https.yaml       # HTTPS 설정
│   ├── seeds/                   # 초기 데이터 및 검증 SQL
│   └── README.md
└── README.md
```

## 관련 문서

- [THE FIT AI 서버](https://github.com/team-2kim/THE_FIT_AI)
- [인프라 및 배포 환경 구성](./infra/README.md)
- [백엔드 데이터베이스 마이그레이션](./backend/src/main/resources/db/migration)
- [AI 가상 피팅 비동기 처리](https://github.com/team-2kim/THE_FIT/pull/22)
- [장바구니 일괄 등록 및 MySQL 데드락 해결](https://github.com/team-2kim/THE_FIT/pull/36)
- [주문 생성 및 재고 동시성 제어](https://github.com/team-2kim/THE_FIT/pull/41)
- [토스페이먼츠 결제 연동 및 결제 결과 대사](https://github.com/team-2kim/THE_FIT/pull/45)
- [주문 내역 및 배송 관리](https://github.com/team-2kim/THE_FIT/pull/46)
- [주문 취소 및 재고 복구](https://github.com/team-2kim/THE_FIT/pull/47)
