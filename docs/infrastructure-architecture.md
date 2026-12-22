# THE FIT 인프라 아키텍처

> 기준일: 2026-12-22  
> 범위: THE_FIT 및 THE_FIT_AI의 AWS 배포 구성과 주요 기술 의사결정  
> 배포 방식: GitHub develop 브랜치 기반 수동 Docker 배포

## 1. 설계 목표

THE FIT은 체형 분석, AI 가상 피팅, 어울림 분석 기능을 제공하는 패션 쇼핑몰이다. 웹 애플리케이션과 AI API를 서로 다른 EC2에 배치하고, 외부 AI API와 Amazon S3를 활용한다.

- 소규모 팀 프로젝트에 적합한 인프라 비용과 운영 복잡도 유지
- 웹 서비스와 AI 서비스의 실행 환경 및 자원 분리
- 외부에 공개할 포트 최소화 및 서버 간 사설 네트워크 통신
- 컨테이너 기반 배포와 데이터 영속성 확보
- 장기 AWS 액세스 키 대신 EC2 IAM 역할을 통한 S3 접근

## 2. 전체 아키텍처

```mermaid
flowchart TB
    USER["사용자 브라우저"]
    DEV["개발자 / 운영자"]
    GH["GitHub<br/>THE_FIT / THE_FIT_AI<br/>develop"]
    GEMINI["Google Gemini API<br/>체형 분석 설명 / 어울림 분석"]
    GMS["SSAFY GMS<br/>가상 피팅"]

    subgraph AWS["AWS · Asia Pacific (Sydney) · ap-southeast-2"]
        SSM["AWS Systems Manager<br/>Session Manager"]
        subgraph VPC["VPC"]
            subgraph SUBNET["Public Subnet"]
                subgraph WEB["EC2 · the-fit-server · t3.small"]
                    subgraph WEB_DOCKER["Docker Compose · THE_FIT"]
                        NGINX["Nginx + Vue.js<br/>80"]
                        SPRING["Spring Boot<br/>8080"]
                        MYSQL[("MySQL<br/>3306")]
                        REDIS[("Redis<br/>6379")]
                        NGINX -->|"/api"| SPRING
                        SPRING --> MYSQL
                        SPRING --> REDIS
                    end
                    DBVOL[("Docker Volume<br/>mysql_data")]
                    PHOTOVOL[("Docker Volume<br/>member_images")]
                    MYSQL --- DBVOL
                    SPRING --- PHOTOVOL
                end
                subgraph AI["EC2 · the-fit-ai-server · t3.small"]
                    subgraph AI_DOCKER["Docker Compose · THE_FIT_AI"]
                        FASTAPI["FastAPI + Uvicorn<br/>8000"]
                    end
                end
            end
        end
        PRODUCT[("Amazon S3<br/>상품 이미지")]
        MEMBER[("Amazon S3<br/>사용자 이미지 버킷 / 피팅 결과")]
        ROLE_WEB["IAM Role<br/>the-fit-ec2-role"]
        ROLE_AI["IAM Role<br/>the-fit-ai-ec2-role"]
    end

    USER -->|"HTTP :80"| NGINX
    SPRING -->|"Private IP :8000<br/>REST API + Service Token"| FASTAPI
    FASTAPI -->|"HTTPS"| GEMINI
    FASTAPI -->|"HTTPS"| GMS
    SPRING -->|"S3 SDK / Presigned URL"| PRODUCT
    SPRING -->|"피팅 결과 저장 / 조회"| MEMBER
    USER -->|"HTTPS · Presigned URL"| PRODUCT
    USER -->|"HTTPS · Presigned URL"| MEMBER

    ROLE_WEB -.->|"인스턴스 역할"| SPRING
    ROLE_AI -.->|"인스턴스 역할"| FASTAPI
    DEV -.->|"서버 접속"| SSM
    SSM -.-> WEB
    SSM -.-> AI
    DEV -.->|"PR / Merge"| GH
    GH -.->|"수동 Pull / Build"| WEB
    GH -.->|"수동 Pull / Build"| AI
```

- 실선은 서비스 요청과 데이터 흐름, 점선은 배포·관리 및 권한 연결을 나타낸다.
- 두 EC2는 같은 VPC와 서브넷에서 사설 IP를 이용해 통신한다. AI API를 호출할 때 공인 IP를 경유하지 않는다.
- 현재 웹 서비스의 외부 진입점은 Nginx의 HTTP 80 포트이다. 도메인 및 웹 서비스 HTTPS는 별도 구축 대상이다.
- AI 서버의 상품 이미지 등록 권한은 향후 크롤링 작업을 고려한 것으로, 현재 AI API의 기본 처리 흐름에는 포함하지 않는다.
- S3 버킷은 VPC 내부 컨테이너가 아니며 별도의 AWS 관리형 스토리지이다.

## 3. 인프라 구성

### 3.1 서버 사양

| 구분 | 웹·백엔드 서버 | AI 서버 |
| --- | --- | --- |
| 인스턴스 이름 | the-fit-server | the-fit-ai-server |
| 인스턴스 유형 | t3.small | t3.small |
| CPU / 메모리 | 2 vCPU / 2 GiB | 2 vCPU / 2 GiB |
| OS | Ubuntu 24.04 LTS (x86_64) | Ubuntu 24.04 LTS (x86_64) |
| 루트 볼륨 | EBS gp3 30 GiB | EBS gp3 20 GiB |
| EBS 암호화 | 활성화 | 활성화 |
| Swap | 2 GiB | 2 GiB |
| CPU 크레딧 모드 | Standard | Standard |
| 네트워크 | Public Subnet, 공인 접근용 IPv4 | Public Subnet, 외부 API 접근용 IPv4 |
| 애플리케이션 | Vue.js, Nginx, Spring Boot, MySQL, Redis | FastAPI, Uvicorn |
| IAM Role | the-fit-ec2-role | the-fit-ai-ec2-role |

서비스 진입점은 고정 공인 IP(Elastic IP)를 사용하는 방향으로 설계하였다. AI 서버에는 별도 Elastic IP를 요구하지 않는다. 실제 Elastic IP 연결 상태는 AWS 콘솔에서 확인한다.

두 서버에 Docker 및 Docker Compose를 설치하고 Docker 데몬의 자동 시작을 설정하였다. 메모리 부족으로 인한 프로세스 종료 위험을 완화하기 위해 Swap을 구성했으나, Swap은 물리 메모리를 대체하는 성능 확장 수단으로 보지 않는다.

### 3.2 웹·백엔드 서버

저장소: `THE_FIT`

| 구성 요소 | 기술 | 포트 | 역할 |
| --- | --- | --- | --- |
| Frontend | Vue.js / Vite | 80 (Nginx 경유) | 사용자 UI |
| Web Server | Nginx | 80 (호스트 공개) | 정적 파일 제공, API Reverse Proxy, SPA 라우팅 |
| Backend | Spring Boot 4.0.10 / Java 21 | 8080 (Docker 내부) | 회원, 상품, 주문 및 AI 기능의 비즈니스 로직 |
| Database | MySQL 8.4.11 | 3306 (Docker 내부) | 회원·상품·피팅 등의 영속 데이터 |
| Cache | Redis 8.2 | 6379 (Docker 내부) | 애플리케이션 임시 데이터 |
| DB Migration | Flyway | - | DB 스키마 버전 및 초기 데이터 관리 |

프론트엔드 빌드 결과물을 Nginx 컨테이너에서 제공한다. Vue 개발 서버를 운영 환경에 별도로 실행하지 않는다.

브라우저는 같은 서비스 주소의 `/api`를 통해 Spring Boot에 접근한다. Nginx는 서비스 이름 `backend`를 이용해 Docker 네트워크 내에서 요청을 전달한다. Spring Boot, MySQL, Redis의 포트는 호스트에 공개하지 않는다.

### 3.3 AI 서버

저장소: `THE_FIT_AI`

| 구성 요소 | 기술 | 역할 |
| --- | --- | --- |
| API 서버 | Python 3.11 / FastAPI / Uvicorn | 내부 AI REST API |
| 체형 분석 | 규칙 기반 판정 + Gemini API | 설문 기반 체형 분류 및 설명 생성 |
| 가상 피팅 | SSAFY GMS (Gemini 이미지 생성 모델) | 사용자 모델과 복수 의류 이미지를 이용한 피팅 이미지 생성 |
| 어울림 분석 | Gemini API | 체형 및 상품 속성을 기반으로 스타일링 설명 생성 |

AI 컨테이너는 호스트의 8000 포트에 연결된다. Spring Boot가 사설 IP로 호출하며, 서비스별 인증 토큰으로 요청을 검증한다.

AI 서버가 생성형 모델을 직접 호스팅하지 않고 외부 API를 호출하는 구조이므로 GPU 인스턴스를 도입하지 않았다.

### 3.4 컨테이너 자원 관리

웹·백엔드 서버의 메모리 제한은 다음과 같이 설정하여 한 컨테이너가 호스트 메모리를 과도하게 점유하는 것을 방지한다.

| 컨테이너 | 메모리 제한 |
| --- | ---: |
| the-fit-frontend | 128 MiB |
| the-fit-backend | 768 MiB |
| the-fit-mysql | 600 MiB |
| the-fit-redis | 128 MiB |

Spring Boot JVM은 `-Xms128m -Xmx384m`로 설정하였다. 실제 EC2 초기 배포에서 네 개의 컨테이너 기동과 Flyway 마이그레이션이 성공하였다. 다만, 초기 기동 성공만으로 동시 요청 처리 용량이 검증된 것은 아니며 부하 테스트와 메모리 모니터링이 필요하다.

## 4. 네트워크 및 보안

### 4.1 네트워크 접근 정책

| 대상 | 포트 | 접근 허용 범위 | 용도 |
| --- | --- | --- | --- |
| 웹 서버 | TCP 80 | 외부 사용자 | 현재 HTTP 서비스 |
| 웹 서버 | TCP 443 | 외부 사용자 (HTTPS 도입 시) | TLS 적용 예정 |
| AI 서버 | TCP 8000 | 웹 서버 Security Group | 내부 AI API |
| 두 EC2 | TCP 22 | 필요 시 승인된 운영자 IP만 | SSH 관리 |
| Spring Boot | TCP 8080 | 웹 서버 Docker 네트워크 | Nginx → Backend |
| MySQL | TCP 3306 | 웹 서버 Docker 네트워크 | Backend → DB |
| Redis | TCP 6379 | 웹 서버 Docker 네트워크 | Backend → Redis |

위 표는 배포 과정에서 결정한 최소 접근 정책이다. 실제 Security Group 규칙은 AWS 콘솔을 기준으로 점검한다. 특히 MySQL, Redis 및 AI API의 외부 공개를 방지한다.

두 EC2를 공개 서브넷에 배치하되 AI API를 공용 인터넷에 개방하지 않는다. 외부 AI API, GitHub, S3 접근 등 아웃바운드 통신에는 인터넷 연결을 사용한다.

SSAFY 네트워크에서 직접 SSH 접속 시 타임아웃이 발생하였으나 원인이 확정된 것은 아니다. 운영 서버 접속은 AWS 콘솔의 Session Manager를 이용하는 방식으로 진행하였다.

### 4.2 IAM 및 자격 증명

| 역할 | 권한 설계 |
| --- | --- |
| the-fit-ec2-role | 상품 이미지 조회·등록 및 사용자 이미지/피팅 결과 저장·조회·삭제 등 백엔드에 필요한 S3 접근 |
| the-fit-ai-ec2-role | 향후 크롤링 및 상품 이미지 등록에 필요한 상품 버킷 접근 |

AI 서버의 권한은 상품 이미지 업무에 한정하며 사용자 이미지 버킷 접근을 기본 권한으로 주지 않는다. 각 역할의 실제 정책은 대상 버킷과 필요한 S3 작업에 한정해 관리한다.

- EC2 인스턴스 프로파일을 통해 임시 AWS 자격 증명을 사용한다.
- IMDSv2 사용을 강제하고, 컨테이너 환경에서 역할 인증이 가능하도록 Metadata hop limit을 2로 설정하였다.
- 운영 백엔드는 `S3_PROFILE`을 비워 AWS SDK의 DefaultCredentialsProvider가 인스턴스 역할을 사용하도록 구성한다.
- 로컬 AWS CLI 프로필 및 임시 인증 정보는 운영 서버에 복사하지 않는다.
- Session Manager 접속용 권한과 애플리케이션 S3 권한을 IAM 정책으로 관리한다.

### 4.3 애플리케이션 보안

- 사용자 API: JWT 인증 및 백엔드 인가 정책
- 내부 AI API: 기능별 서비스 토큰 (체형 분석 / 가상 피팅 / 어울림 분석)
- 환경 변수: DB 비밀번호, JWT Secret, 서비스 토큰, 외부 API 키 등을 각 서버의 `.env.prod`에서 관리
- 설정 파일: 실제 `.env.prod`는 Git 및 이미지 빌드 대상에서 제외하고, 예시 파일에 키 이름만 관리
- S3: 버킷 비공개 접근을 전제로 객체별 Presigned URL 사용
- HTTP 운영 검증 중에는 실제 개인정보나 결제 정보를 입력하지 않으며, 사용자 공개 전 HTTPS를 적용한다.

## 5. 데이터 저장 및 처리 흐름

### 5.1 저장소 분리

| 데이터 | 저장 위치 | 관리 방식 |
| --- | --- | --- |
| 회원, 상품, 분석 및 피팅 메타데이터 | MySQL | Docker named volume `mysql_data` |
| 상품 이미지 | S3 상품 이미지 버킷 | DB에 객체 키 저장, 조회 시 Presigned URL 생성 |
| 회원이 등록한 전신 사진 | 백엔드 서버 로컬 파일 | Docker named volume `member_images` |
| AI 가상 피팅 결과 이미지 | S3 사용자 이미지 버킷 | Spring Boot가 저장 및 조회 |
| 임시 서비스 데이터 | Redis | 캐시 및 단기 데이터 |

상품 이미지 경로는 `musinsa/{상품코드}/{파일명}` 형태로 관리한다. `product_images.image_url`에는 S3 객체 키를 저장하고, 상품 조회 시 백엔드가 다운로드용 Presigned URL로 변환해 반환한다.

회원 전신 사진은 현재 로컬 볼륨에 저장되며 S3 저장 방식으로 일괄 전환된 상태는 아니다. 컨테이너가 삭제되거나 재생성되어도 볼륨을 보존하면 파일이 유지되지만, EC2 및 EBS의 장애에 대비한 별도 백업이 필요하다.

### 5.2 상품 조회

1. 브라우저가 Nginx를 통해 상품 목록 API를 호출한다.
2. Spring Boot가 MySQL에서 상품 및 이미지 객체 키를 조회한다.
3. EC2 IAM Role로 S3 Presigned URL을 생성하고 API 응답에 포함한다.
4. 브라우저가 해당 URL로 S3에서 이미지를 직접 조회한다.

### 5.3 체형 분석 및 AI 가상 피팅

1. 사용자가 설문 또는 가상 피팅 요청을 웹 서비스로 전송한다.
2. Spring Boot가 사용자 인증과 비즈니스 검증을 진행한다.
3. Spring Boot가 AI 서버의 사설 IP로 인증된 내부 API 요청을 전송한다.
4. FastAPI가 규칙 기반 분석 또는 외부 생성형 AI API를 호출한다.
5. Spring Boot가 AI 응답을 받아 결과 및 상태를 관리하고, 피팅 결과 이미지를 S3에 저장한다.
6. 사용자는 처리 상태 및 결과를 웹 서비스에서 조회한다.

가상 피팅은 백엔드의 비동기 처리 구조를 사용한다. 여러 의류의 피팅을 한 번의 AI 호출로 처리하는 방식으로 외부 API 호출 횟수를 줄인다.

### 5.4 초기 상품 데이터 이관

개발 DB에 존재하던 상품 관련 데이터만 SQL 덤프로 추출하고 S3를 임시 전송 경로로 사용해 EC2의 MySQL로 이관하였다. 전송 전후 SHA-256 해시가 동일한 것을 확인하였다.

| 테이블 | 이관 후 확인된 행 수 |
| --- | ---: |
| collected_products | 260 |
| products | 239 |
| product_images | 1,457 |
| product_options | 239 |

카테고리 24건과 스타일 6건은 Flyway 초기 데이터로 생성되었다. 운영 서버에서도 V1~V11 마이그레이션이 적용된 것을 확인하였다. 임시 이관 파일의 S3 객체는 작업 종료 후 정리 여부를 확인한다.

향후 AI 서버에서 크롤링 작업을 실행할 수 있도록 IAM 역할을 분리하였으나, AI 서버에서 운영 MySQL로 직접 데이터를 등록하는 경로는 현재 구성의 일부가 아니다. 도입 시 접근 경로 및 DB 권한을 별도로 설계한다.

## 6. 배포 아키텍처

### 6.1 저장소 및 배포 책임

| 저장소 | 배포 대상 | 구성 |
| --- | --- | --- |
| THE_FIT | the-fit-server | Backend, Frontend, MySQL, Redis |
| THE_FIT_AI | the-fit-ai-server | AI API |

두 저장소 모두 `develop` 브랜치를 배포 기준으로 사용한다. 기능 브랜치의 변경사항은 PR을 통해 반영하고, 운영 서버에서 직접 가져와 빌드한다.

```mermaid
flowchart LR
    DEV["개발 / 테스트"] --> PR["GitHub PR"]
    PR --> MERGE["develop Merge"]
    MERGE --> PULL["EC2에서 Git Pull"]
    PULL --> BUILD["Docker Image Build"]
    BUILD --> UP["Docker Compose Up"]
    UP --> CHECK["로그 / API / 화면 점검"]
```

CI/CD 파이프라인 및 별도 컨테이너 레지스트리를 도입하지 않는다. 각 EC2는 GitHub에 읽기 전용 배포 키로 접근하고 필요한 이미지를 현장에서 빌드한다.

### 6.2 운영 설정 분리

| 구분 | 구성 파일 | 용도 |
| --- | --- | --- |
| THE_FIT | `infra/compose.prod.yaml` | 운영 컨테이너 구성 |
| THE_FIT | `infra/.env.prod` | 운영 환경 변수 |
| THE_FIT | `infra/compose.local.yaml` | 로컬 검증용 추가 구성 (운영 미사용) |
| THE_FIT | `backend/Dockerfile` | 백엔드 이미지 빌드 |
| THE_FIT | `frontend/Dockerfile`, `frontend/nginx.conf` | 프론트엔드 이미지 및 Reverse Proxy |
| THE_FIT_AI | `compose.prod.yaml`, `.env.prod`, `Dockerfile` | AI 서버 운영 구성 |

운영 서버는 로컬 개발 PC의 AWS CLI 프로필 및 자격 증명에 의존하지 않는다. 프론트엔드는 API 주소 등 공개 가능한 빌드 환경 변수만 사용하며, 비밀 키를 프론트엔드 번들에 포함하지 않는다.

### 6.3 수동 배포 절차

1. GitHub의 `develop` 브랜치에 배포할 변경사항을 반영한다.
2. 해당 EC2에 접속하여 `git pull --ff-only`로 소스를 업데이트한다.
3. 운영 환경 변수 및 Compose 구성을 확인한다.
4. 변경 대상 Docker 이미지를 빌드한다. 웹 서버에서는 메모리 부담을 줄이기 위해 순차 빌드한다.
5. Docker Compose로 컨테이너를 실행하거나 재생성한다.
6. 컨테이너 상태, 애플리케이션 로그, API 및 실제 화면을 확인한다.

배포 및 재배포 과정에서 MySQL과 회원 이미지의 named volume을 유지한다. 스키마 변경 배포 전에는 DB 백업을 수행한다. 상세 실행 명령은 배포 가이드에서 별도로 관리한다.

## 7. 주요 기술 의사결정

| 항목 | 선택 | 결정 이유 / 트레이드오프 |
| --- | --- | --- |
| 서버 구성 | t3.small 2대 | 웹과 AI의 실행 환경, 자원 및 배포 단위 분리. 서버 관리 대상과 고정비는 증가하지만 각각의 부하에 맞게 독립적으로 확장 가능 |
| 리전 | ap-southeast-2 (Sydney) | 프로젝트에서 사용 가능한 AWS 환경에 맞춤 |
| 서버 통신 | 동일 VPC 내 사설 IP | 외부 공개 최소화 및 공인 IP 경유 방지 |
| 웹 진입점 | Nginx | 정적 프론트엔드 배포와 API 프록시를 한 진입점으로 제공 |
| 데이터베이스 | EC2 내 Docker MySQL | 별도 RDS 인스턴스 비용을 줄이고 기존 Compose 구성 재사용. DB 백업·복구 및 자원 관리는 직접 담당 |
| Redis | EC2 내 Docker Redis | 기존 애플리케이션의 임시 데이터 처리 기능을 유지하면서 별도 관리형 서비스 비용 방지 |
| 객체 스토리지 | Amazon S3 | 이미지와 비즈니스 데이터를 분리하고 브라우저에서 상품 이미지를 직접 조회 |
| AWS 인증 | EC2 IAM Role | 운영 서버의 고정 AWS 접근 키 관리 배제 |
| AI 연동 | 외부 Gemini / GMS API | GPU 인프라 구축 없이 AI 기능 활용. 비용, API 한도, 외부 장애에 대한 의존성 존재 |
| 배포 | 수동 Docker Compose | 소규모 팀의 배포 빈도와 개발 기간을 고려해 CI/CD 초기 구축 및 관리 부담 축소 |
| 네트워크 구성 | 공개 서브넷 + Security Group | NAT Gateway 및 로드밸런서 없이 단순한 비용 구조 유지. 다중 AZ 및 고가용성은 제공하지 않음 |

## 8. 구축 및 검증 현황

2026-12-22 배포 당시의 실행 로그와 테스트 결과 기준이다. 아래 표는 실시간 운영 상태를 나타내지 않는다.

| 항목 | 상태 | 확인 내용 |
| --- | --- | --- |
| EC2 및 실행 환경 | 완료 | 두 EC2 생성, Docker 동작 확인, Swap 구성 |
| AI API 컨테이너 | 완료 | 헬스체크 및 EC2 간 내부 통신 성공 |
| 웹·백엔드 컨테이너 | 완료 | Frontend, Backend, MySQL, Redis 기동 확인 |
| Nginx → Spring Boot | 연결 확인 | Backend 8080 응답 수신. 인증이 필요한 헬스 엔드포인트는 401 응답 |
| DB 마이그레이션 | 완료 | Flyway V1~V11 적용 및 카테고리·스타일 확인 |
| 초기 상품 데이터 | 완료 | 개발 DB에서 상품 239건 및 관련 데이터 이관 |
| IAM Role 및 S3 접근 | 일부 확인 | EC2에서 STS 역할 및 S3 목록 조회 성공. 앱의 이미지 조회는 추가 검증 필요 |
| HTTP 웹 접속 | 확인 | Nginx 200 응답 및 외부 화면 접근 |
| 전신 사진 저장 | 로컬 검증 완료 | 이미지 저장 경로 권한 및 볼륨 유지 확인. EC2 동작 재검증 필요 |
| 체형 분석 | 확인 | 운영 AI 서버에서 내부 체형 분석 API 200 응답 |
| 가상 피팅 | 추가 확인 필요 | 운영 AI API 503 응답 발생, GMS 설정값이 비어 있는 상태 확인 |
| 도메인 / HTTPS | 미구축 | 웹 서비스 TLS 도입 필요 |
| 결제 | 개발 중 | 배포 당시 develop 브랜치에 미반영 |
| 백업 / 모니터링 | 추가 구성 필요 | 자동 백업·복구 검증 및 지속적인 리소스 관측 필요 |

## 9. 운영 한계 및 개선 계획

현재 구성은 초기 서비스 배포와 기능 검증을 목표로 한다. 고가용성 및 무중단 배포를 보장하지 않는다.

| 우선순위 | 개선 항목 | 목표 |
| --- | --- | --- |
| 1 | ~~도메인 및 HTTPS~~(완료) | 인증서 적용, HTTP에서 HTTPS로 전환, 사용자 정보 보호 |
| 1 | 서비스 통합 검증 | S3 이미지 조회, 사진 업로드, AI 토큰 및 GMS 키 확인, 가상 피팅·어울림 분석 재검증 |
| 1 | DB 및 이미지 백업 | MySQL과 로컬 회원 이미지 백업 자동화, 복구 테스트 및 임시 이관 파일 정리 |
| 2 | 로그 및 모니터링 | 로그 용량 관리, CPU 크레딧·메모리·Swap·디스크·API 오류 관찰 |
| 2 | 부하 테스트 | AI 동시 요청, MySQL 메모리 및 응답 지연을 측정해 인스턴스 사양 검토 |
| 3 | 운영 확장 | 필요 시 RDS, 별도 Redis, 로드밸런서, CI/CD 도입 검토 |

웹·백엔드 서버 장애 시 웹 서비스와 DB가 함께 영향을 받으며, AI 서버 장애 시 AI 관련 기능이 중단될 수 있다. 배포 시 컨테이너 재생성으로 일시적인 중단이 발생할 수 있다. 사용량과 운영 요구사항에 따라 단계적으로 개선한다.
