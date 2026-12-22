# THE FIT 인프라 환경 구성

Docker Compose를 사용하여 팀원의 로컬 개발 환경과 AWS 운영 환경을 구성합니다.

| 구분 | 실행 방식 | Compose 파일 / 환경변수 |
| --- | --- | --- |
| 로컬 개발 | Spring Boot, Vue 로컬 실행 / MySQL, Redis 컨테이너 실행 | `compose.yaml`, `.env` |
| 로컬 Docker 검증 | 전체 서비스 컨테이너 실행 (필요 시) | `compose.prod.yaml` + `compose.local.yaml`, `.env.prod` |
| AWS 운영 | Vue/Nginx, Spring Boot, MySQL, Redis 컨테이너 실행 | `compose.prod.yaml` + `compose.https.yaml`, `.env.prod` |

AI API는 별도의 `THE_FIT_AI` 저장소 및 EC2에서 운영합니다.

- [로컬 개발 환경](#1-개발-환경): 1~13절
- [AWS 운영 환경 및 HTTPS 가이드](#14-aws-운영-환경): 14~17절

1~13절의 명령어는 로컬 개발 환경에만 해당합니다. 운영 서버에서는 14절 이후의 명령어를 사용합니다.

## 1. 개발 환경

| 구분 | 버전 | 기본 포트 |
| --- | --- | --- |
| MySQL | 8.4.11 | 3307 |
| Redis | 8.2 | 6379 |
| Docker | Docker Desktop | - |
| Docker Compose | V2 | - |

MySQL과 Redis는 로컬 환경에서만 접근할 수 있도록 설정되어 있습니다.

## 2. 사전 준비

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) 설치
- Windows 사용자의 경우 WSL 2 환경 구성
- Docker Desktop 실행

Docker 설치 및 실행 상태를 확인합니다.

```bash
docker --version
docker compose version
docker info
```

## 3. 디렉토리 구조

```text
THE_FIT/
├── backend/
├── frontend/
│   ├── Dockerfile
│   ├── nginx.conf
│   └── nginx.https.conf
├── infra/
│   ├── compose.yaml
│   ├── compose.prod.yaml
│   ├── compose.local.yaml
│   ├── compose.https.yaml
│   ├── .env.example
│   ├── .env.prod.example
│   ├── .env
│   ├── .env.prod
│   ├── scripts/
│   │   └── reload-nginx.sh
│   ├── .gitignore
│   └── README.md
└── .gitignore
```

| 파일 | 설명 |
| --- | --- |
| `compose.yaml` | 로컬 MySQL 및 Redis 컨테이너 실행 설정 |
| `compose.prod.yaml` | 웹·백엔드 운영 컨테이너 구성 |
| `compose.local.yaml` | 로컬 전체 컨테이너 검증용 추가 설정 |
| `compose.https.yaml` | 운영 HTTPS 포트 및 인증서 볼륨 연결 |
| `frontend/nginx.conf` | 기본 HTTP 및 API Reverse Proxy 설정 |
| `frontend/nginx.https.conf` | 운영 HTTPS 및 HTTP 리다이렉트 설정 |
| `scripts/reload-nginx.sh` | 인증서 갱신 후 Nginx Reload용 스크립트 |
| `.env.prod.example` | 운영 환경변수 템플릿 |
| `.env.prod` | 실제 운영 환경변수 (Git 제외) |
| `.env.example` | 환경변수 설정 템플릿 |
| `.env` | 로컬 환경에서 사용할 실제 환경변수 |
| `.gitignore` | 민감정보 및 로컬 설정 파일 Git 제외 |
| `README.md` | 로컬 개발 및 운영 환경 실행 가이드 |

## 4. 환경변수 설정

프로젝트 루트에서 `infra` 디렉토리로 이동합니다.

```bash
cd infra
```

`.env.example` 파일을 복사하여 `.env` 파일을 생성합니다.

### Windows PowerShell

```powershell
Copy-Item .env.example .env
```

### Git Bash / macOS / Linux

```bash
cp .env.example .env
```

생성한 `.env` 파일의 환경변수를 확인하고 필요한 값을 수정합니다.

```dotenv
# DB
DB_HOST=127.0.0.1
DB_PORT=3307
DB_NAME=theFit
DB_USER=theFit
DB_PASSWORD=your_db_password
MYSQL_ROOT_PASSWORD=your_root_password

# Redis
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
```

| 환경변수 | 설명 |
| --- | --- |
| `DB_HOST` | MySQL 접속 호스트 |
| `DB_PORT` | MySQL 접속 포트 |
| `DB_NAME` | 최초 생성할 데이터베이스 이름 |
| `DB_USER` | 애플리케이션에서 사용할 DB 계정 |
| `DB_PASSWORD` | 애플리케이션 DB 계정 비밀번호 |
| `MYSQL_ROOT_PASSWORD` | MySQL 관리자 비밀번호 |
| `REDIS_HOST` | Redis 접속 호스트 |
| `REDIS_PORT` | Redis 접속 포트 |

`DB_PASSWORD`와 `MYSQL_ROOT_PASSWORD`에는 실제 사용할 비밀번호를 설정합니다.

**`.env` 파일은 GitHub에 업로드하지 않습니다.**

## 5. Docker 컨테이너 실행

Docker Desktop이 실행 중인지 확인합니다.

### 5.1 설정 파일 검증

```bash
docker compose config --quiet
```

오류 메시지가 출력되지 않으면 설정 파일 검증에 성공한 것입니다.

### 5.2 컨테이너 생성 및 실행

```bash
docker compose up -d
```

최초 실행 시 다음 작업이 수행됩니다.

- MySQL 및 Redis 이미지 다운로드
- Docker 네트워크 생성
- MySQL 데이터 저장용 볼륨 생성
- MySQL 데이터베이스 및 사용자 초기화
- MySQL 및 Redis 컨테이너 실행

최초 실행 시 이미지 다운로드 및 MySQL 초기화로 인해 시간이 소요될 수 있습니다.

### 5.3 컨테이너 상태 확인

```bash
docker compose ps
```

다음 컨테이너가 실행되었는지 확인합니다.

| 컨테이너 | 정상 상태 |
| --- | --- |
| `theFit-team-db-mysql-1` | healthy |
| `theFit-team-db-redis-1` | healthy |

두 컨테이너가 모두 `healthy` 상태가 된 후 백엔드를 실행합니다.

### 5.4 컨테이너 로그 확인

전체 로그 확인:

```bash
docker compose logs
```

MySQL 로그 확인:

```bash
docker compose logs -f mysql
```

Redis 로그 확인:

```bash
docker compose logs -f redis
```

실시간 로그 조회는 `Ctrl + C`로 종료할 수 있습니다. 컨테이너는 계속 실행됩니다.

## 6. MySQL 접속

DBeaver 또는 MySQL Workbench에서 다음 정보를 사용하여 접속합니다.

| 항목 | 설정값 |
| --- | --- |
| Host | 127.0.0.1 |
| Port | 3307 |
| Database | theFit |
| Username | theFit |
| Password | `.env`의 `DB_PASSWORD` |

포트 또는 계정 정보를 변경한 경우 `.env`에 설정된 값을 사용합니다.

터미널에서 직접 접속할 수도 있습니다.

```bash
docker compose exec mysql mysql -u theFit -p theFit
```

접속 후 데이터베이스를 확인합니다.

```sql
SHOW DATABASES;
SELECT DATABASE();
SELECT VERSION();
```

## 7. Redis 접속

Redis CLI를 사용하여 연결 상태를 확인합니다.

```bash
docker compose exec redis redis-cli ping
```

정상적으로 연결되면 다음 결과가 출력됩니다.

```text
PONG
```

Redis CLI에 직접 접속하려면 다음 명령어를 실행합니다.

```bash
docker compose exec redis redis-cli
```

Redis는 로컬 개발용 임시 데이터 저장소로 사용하며, 현재 영속성 설정은 비활성화되어 있습니다.

따라서 Redis 서버가 재시작되면 기존 데이터가 유실됩니다.

## 8. Spring Boot 연동

백엔드의 `application.properties`는 `infra/.env` 파일을 참조하도록 설정되어 있습니다.

```properties
spring.application.name=theFit

# Environment
spring.config.import=optional:file:../infra/.env[.properties]

# MySQL
spring.datasource.url=jdbc:mysql://${DB_HOST:127.0.0.1}:${DB_PORT:3306}/${DB_NAME}
spring.datasource.username=${DB_USER}
spring.datasource.password=${DB_PASSWORD}
spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

# Redis
spring.data.redis.host=${REDIS_HOST:127.0.0.1}
spring.data.redis.port=${REDIS_PORT:6379}

# MyBatis
mybatis.mapper-locations=classpath:/mapper/**/*.xml
mybatis.configuration.map-underscore-to-camel-case=true
```

별도의 `backend/.env` 파일은 생성하지 않습니다. 운영 컨테이너에서는 `.env.prod`를 환경변수로 주입하며 로컬 파일에 의존하지 않습니다.

IntelliJ에서 `backend` 디렉토리를 프로젝트로 열고 실행합니다.

### IntelliJ 실행 설정

`Run → Edit Configurations`에서 다음 항목을 확인합니다.

| 항목 | 설정값 |
| --- | --- |
| JDK | Java 21 |
| Working directory | THE_FIT/backend |
| Main class | com.theFit.theFitApplication |

환경변수 파일을 상대 경로로 참조하므로 Working directory는 반드시 `backend` 디렉토리로 설정합니다.

### 터미널 실행

`backend` 디렉토리에서 실행합니다.

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

Git Bash / macOS / Linux:

```bash
./mvnw spring-boot:run
```

## 9. Docker 컨테이너 관리

모든 명령어는 `infra` 디렉토리에서 실행합니다.

### 컨테이너 중지

```bash
docker compose stop
```

### 중지된 컨테이너 다시 실행

```bash
docker compose start
```

### 컨테이너 재시작

```bash
docker compose restart
```

### 컨테이너 및 네트워크 제거

```bash
docker compose down
```

MySQL 데이터는 Docker Named Volume에 저장되므로 `docker compose down`을 실행해도 유지됩니다.

### 설정 변경 후 재실행

`.env` 또는 `compose.yaml`을 변경한 경우 다음 명령어를 실행합니다.

```bash
docker compose up -d
```

### 데이터베이스 초기화

```bash
docker compose down -v
docker compose up -d
```

**주의: `docker compose down -v`를 실행하면 MySQL 볼륨이 삭제되어 기존 데이터베이스 및 데이터가 모두 제거됩니다. 운영 서버에서는 실행하지 않습니다.**

데이터베이스를 초기화해야 하는 경우에만 실행합니다.

## 10. 주요 명령어

| 명령어 | 설명 |
| --- | --- |
| `docker compose up -d` | 컨테이너 생성 및 실행 |
| `docker compose ps` | 컨테이너 상태 확인 |
| `docker compose logs -f` | 실시간 로그 확인 |
| `docker compose stop` | 컨테이너 중지 |
| `docker compose start` | 중지된 컨테이너 실행 |
| `docker compose restart` | 컨테이너 재시작 |
| `docker compose down` | 컨테이너 및 네트워크 제거 |
| `docker compose down -v` | 컨테이너, 네트워크 및 볼륨 제거 |
| `docker compose config --quiet` | Compose 설정 검증 |

## 11. 트러블슈팅

### 11.1 Docker Engine 연결 오류

```text
failed to connect to the docker API
dockerDesktopLinuxEngine
```

Docker Desktop이 실행되지 않았거나 Docker Engine에 연결할 수 없는 상태입니다.

Docker Desktop을 실행한 후 다음 명령어로 상태를 확인합니다.

```bash
docker version
```

Client와 Server 정보가 모두 출력되면 컨테이너를 다시 실행합니다.

### 11.2 포트 충돌

```text
ports are not available
bind: An attempt was made to access a socket
```

기존 프로그램이 해당 포트를 사용 중이거나 Windows에서 포트 사용을 제한하고 있을 수 있습니다.

Windows PowerShell에서 포트 사용 여부를 확인합니다.

```powershell
netstat -ano | findstr :3307
netstat -ano | findstr :6379
```

Windows 예약 포트를 확인합니다.

```powershell
netsh interface ipv4 show excludedportrange protocol=tcp
```

포트 충돌이 발생하면 `.env`에서 사용 가능한 포트로 변경합니다.

```dotenv
DB_PORT=3308
REDIS_PORT=6380
```

변경 후 다시 실행합니다.

```bash
docker compose up -d
```

### 11.3 Spring Boot DataSource 설정 오류

```text
Failed to configure a DataSource
```

다음 항목을 확인합니다.

- `infra/.env` 파일 존재 여부
- MySQL 컨테이너 실행 여부
- `application.properties`의 환경변수 참조 설정
- IntelliJ Working directory 설정
- DB 접속 정보 및 포트 일치 여부

### 11.4 MySQL 계정 인증 오류

```text
Access denied for user
```

`.env`에 설정된 계정과 비밀번호가 실제 MySQL 계정 정보와 일치하는지 확인합니다.

MySQL 계정 및 데이터베이스 초기화는 데이터 볼륨이 비어 있는 최초 실행 시 수행됩니다.

이미 생성된 볼륨이 있다면 `.env`의 비밀번호를 변경하더라도 기존 MySQL 계정의 비밀번호는 자동으로 변경되지 않습니다.

기존 데이터를 유지해야 하는 경우 MySQL에서 계정 비밀번호를 직접 변경해야 합니다.

### 11.5 컨테이너 상태가 unhealthy인 경우

해당 컨테이너의 로그를 확인합니다.

```bash
docker compose logs mysql
docker compose logs redis
```

MySQL은 최초 초기화 과정에서 시간이 소요될 수 있으므로 잠시 기다린 후 상태를 다시 확인합니다.

```bash
docker compose ps
```

## 12. 로컬 데이터 및 보안 관리 정책

- MySQL 데이터는 Docker Named Volume을 사용하여 유지합니다.
- MySQL 서버의 문자셋은 `utf8mb4`를 사용합니다.
- MySQL 서버의 시간대는 UTC로 통일합니다.
- Redis는 영속성을 비활성화하여 임시 데이터 저장 용도로 사용합니다.
- MySQL과 Redis는 `127.0.0.1`에 바인딩하여 외부 접근을 제한합니다.
- 컨테이너 로그는 파일당 최대 10MB, 최대 3개로 제한합니다.
- 실제 환경변수가 포함된 `.env` 파일은 GitHub에 업로드하지 않습니다.
- 로컬 개발용 계정 및 비밀번호를 운영 환경에서 재사용하지 않습니다.

## 13. 최초 실행 체크리스트

- [ ] Docker Desktop 설치 및 실행
- [ ] 프로젝트 Clone
- [ ] `infra` 디렉토리 이동
- [ ] `.env.example` 복사 및 `.env` 생성
- [ ] 환경변수 설정
- [ ] `docker compose up -d` 실행
- [ ] MySQL 및 Redis healthy 상태 확인
- [ ] MySQL 접속 확인
- [ ] Redis PING 테스트
- [ ] Spring Boot 실행 및 DB 연결 확인

---

## 14. AWS 운영 환경

### 14.1 구성

AWS Asia Pacific (Sydney, `ap-southeast-2`) 리전에 EC2 t3.small 두 대를 구성합니다. 웹·백엔드 서버에는 Vue/Nginx, Spring Boot, MySQL, Redis를 배포하고, AI 서버에는 별도 저장소인 THE_FIT_AI를 배포합니다.

| 구성 요소 | 역할 |
| --- | --- |
| DuckDNS | 서비스 도메인 `thefit.duckdns.org` |
| Nginx | HTTP/HTTPS 진입점, 정적 파일 제공 및 API Reverse Proxy |
| Let's Encrypt | SSL 인증서 발급 |
| Certbot | 인증서 발급 및 자동 갱신 |
| EC2 IAM Role | 애플리케이션 S3 접근 |
| Docker Compose | 컨테이너 실행 및 관리 |

브라우저는 HTTPS로 Nginx에 접근합니다. Spring Boot와 AI 서버는 VPC 내 사설 IP를 이용해 통신합니다. MySQL, Redis, Spring Boot의 내부 포트는 호스트에 공개하지 않습니다.

- 배포 기준: `develop` 브랜치
- 배포 방식: 수동 Git Pull 및 Docker 이미지 빌드
- 서비스 주소: [https://thefit.duckdns.org](https://thefit.duckdns.org)
- 상세 설계: [인프라 아키텍처](../docs/infrastructure-architecture.md)

### 14.2 사전 준비

- 웹·백엔드 EC2에 Ubuntu, Git, Docker 및 Docker Compose 설치
- 저장소를 `~/apps/THE_FIT`에 Clone하고 `develop` 브랜치 선택
- DuckDNS 도메인에 웹 서버의 공인 IP 연결 (고정 IP 연결 여부 확인)
- 웹 서버 Security Group의 TCP 80, 443 인바운드 허용
- AI 서버 TCP 8000은 웹 서버 Security Group에서만 접근하도록 설정
- EC2에 S3 접근에 필요한 IAM Role 연결

### 14.3 운영 환경변수

웹 서버 EC2에서 실행합니다. 기존 운영 파일이 있는 경우 덮어쓰지 않습니다.

```bash
cd ~/apps/THE_FIT/infra

if [ ! -f .env.prod ]; then
    cp .env.prod.example .env.prod
    chmod 600 .env.prod
fi

nano .env.prod
```

운영 키를 입력합니다. 값은 저장소에 커밋하지 않습니다.

| 항목 | 설정 기준 |
| --- | --- |
| DB / JWT | 운영 DB 계정, 비밀번호, JWT Secret |
| AI_BASE_URL | AI 서버의 사설 IP와 8000 포트 |
| 서비스 토큰 | AI 서버와 동일한 기능별 토큰 |
| S3_REGION | ap-southeast-2 |
| S3_PROFILE | 공란 (EC2 IAM Role 사용) |
| S3_PRODUCT_BUCKET / S3_USER_BUCKET | 실제 사용할 S3 버킷 |
| 결제 관련 설정 | 결제 기능 도입 시 HTTPS 서비스 주소와 운영 정책에 일치하도록 설정 |

`compose.prod.yaml`에서 사용하는 나머지 필수 변수는 `.env.prod.example` 및 애플리케이션 설정을 기준으로 입력합니다. AWS 장기 액세스 키 또는 로컬 AWS 프로필의 자격 증명은 운영 서버로 복사하지 않습니다.

## 15. 최초 HTTPS 설정

인증서가 이미 발급되어 있고 HTTPS가 정상 동작하는 환경에서는 이 절을 반복하지 않고 17절의 재배포 절차를 사용합니다.

### 15.1 Certbot 설치

```bash
sudo apt update
sudo apt install -y certbot

sudo mkdir -p /var/www/certbot/.well-known/acme-challenge
```

### 15.2 최초 발급을 위한 HTTP 컨테이너 실행

최초 배포에서는 인증서가 아직 없으므로 `compose.https.yaml`을 바로 적용하지 않습니다. 임시 Compose 파일로 ACME Challenge 경로만 Nginx에 연결합니다.

```bash
cd ~/apps/THE_FIT/infra

BOOTSTRAP=$(mktemp /tmp/the-fit-acme-XXXXXX.yaml)

cat > "$BOOTSTRAP" <<'YAML'
services:
  frontend:
    volumes:
      - /var/www/certbot/.well-known/acme-challenge:/usr/share/nginx/html/.well-known/acme-challenge:ro
YAML
```

메모리 부담을 줄이기 위해 순차적으로 이미지를 빌드하고 컨테이너를 기동합니다.

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f "$BOOTSTRAP"     config --quiet

docker compose --env-file .env.prod     -f compose.prod.yaml -f "$BOOTSTRAP"     build backend

docker compose --env-file .env.prod     -f compose.prod.yaml -f "$BOOTSTRAP"     build frontend

docker compose --env-file .env.prod     -f compose.prod.yaml -f "$BOOTSTRAP"     up -d --no-build
```

인증서 검증 경로를 확인합니다.

```bash
echo "the-fit-acme-test" | sudo tee     /var/www/certbot/.well-known/acme-challenge/test.txt

curl -f http://thefit.duckdns.org/.well-known/acme-challenge/test.txt
```

외부에서도 위 URL의 응답이 `the-fit-acme-test`인지 확인합니다. Vue의 HTML이 반환되면 파일 또는 볼륨 연결을 먼저 점검합니다.

```bash
sudo rm /var/www/certbot/.well-known/acme-challenge/test.txt
```

### 15.3 SSL 인증서 발급

```bash
sudo certbot certonly     --webroot     -w /var/www/certbot     -d thefit.duckdns.org
```

이메일 주소를 입력하고 이용약관에 동의한 뒤 인증서가 발급되었는지 확인합니다.

```bash
sudo certbot certificates
```

| 항목 | 경로 |
| --- | --- |
| 인증서 | `/etc/letsencrypt/live/thefit.duckdns.org/fullchain.pem` |
| 개인 키 | `/etc/letsencrypt/live/thefit.duckdns.org/privkey.pem` |

### 15.4 Nginx HTTPS 적용

`frontend/nginx.https.conf`는 443 포트에서 TLS를 처리하고 일반 HTTP 요청을 HTTPS로 리다이렉트합니다. ACME Challenge 경로는 인증서 발급·갱신을 위해 HTTP 접근을 유지합니다.

`infra/compose.https.yaml`은 443 포트, HTTPS용 Nginx 설정, ACME Challenge 경로와 발급된 인증서 디렉터리를 연결합니다. 인증서는 심볼릭 링크를 사용하므로 `live` 및 `archive`의 해당 도메인 디렉터리를 모두 읽기 전용으로 연결합니다.

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     config --quiet

docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     run --rm --no-deps frontend nginx -t
```

설정 검증 성공 후 프론트엔드만 재생성합니다.

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     up -d --no-deps --no-build --force-recreate frontend
```

HTTP 및 HTTPS 응답을 확인한 후 임시 Compose 파일을 정리합니다.

```bash
curl -I http://thefit.duckdns.org
curl -I https://thefit.duckdns.org

rm -f "$BOOTSTRAP"
```

HTTP는 301 리다이렉트, HTTPS는 200 응답을 확인합니다. 프론트엔드 컨테이너 재생성 시 웹 접속이 일시적으로 중단될 수 있습니다.

## 16. SSL 인증서 자동 갱신

Certbot은 인증서 만료를 주기적으로 확인하고 갱신이 필요한 경우 자동으로 갱신합니다. 성공적인 갱신 후 Deploy Hook을 통해 Nginx 설정 검사 및 Reload를 실행합니다.

### 16.1 Timer 활성화

```bash
sudo systemctl enable --now certbot.timer

systemctl is-enabled certbot.timer
systemctl is-active certbot.timer
systemctl list-timers --all certbot.timer
```

### 16.2 Deploy Hook 설치

```bash
cd ~/apps/THE_FIT/infra

sudo mkdir -p /etc/letsencrypt/renewal-hooks/deploy

sudo install -m 755 scripts/reload-nginx.sh     /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
```

스크립트는 LF 줄바꿈으로 저장합니다. Git에 파일을 추가하거나 수정하는 것만으로 설치된 Hook이 갱신되지는 않으므로 스크립트 변경 시 설치 명령을 다시 실행합니다.

### 16.3 모의 갱신 테스트

```bash
sudo certbot renew --dry-run --run-deploy-hooks
```

정상 결과:

```text
Congratulations, all simulated renewals succeeded
```

실제 운영 인증서는 변경하지 않습니다. Nginx 설정 검사 및 Reload 동작을 함께 확인합니다. Nginx가 정상 로그를 stderr로 출력하여 `Hook 'deploy-hook' ran with error output` 메시지가 나타날 수 있으므로 설정 검사 성공 및 Hook 종료 상태도 함께 확인합니다.

인증서 갱신을 위해 80 포트와 ACME Challenge 경로를 유지합니다.

## 17. 운영 배포 및 관리

### 17.1 재배포

PR이 develop에 반영된 이후 웹 서버 EC2에서 실행합니다. 기존 배포 중 직접 생성한 파일 등 미반영 변경사항은 별도 백업하고 충돌 여부를 확인한 뒤 업데이트합니다.

```bash
cd ~/apps/THE_FIT

git status --short
git branch --show-current
git pull --ff-only origin develop

cd infra
```

운영 Compose 구성을 검증하고 순차적으로 빌드합니다.

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     config --quiet

docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     build backend

docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     build frontend
```

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     up -d --no-build
```

HTTPS가 적용된 운영 서버에서는 두 Compose 파일을 항상 함께 지정합니다.

### 17.2 운영 검증

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     ps

docker logs --tail 100 the-fit-backend
docker logs --tail 50 the-fit-frontend

curl -I http://thefit.duckdns.org
curl -I https://thefit.duckdns.org

docker stats --no-stream
free -h
df -h /
```

| 검증 항목 | 정상 결과 |
| --- | --- |
| MySQL / Redis | healthy |
| Spring Boot / Nginx | 실행 상태 및 오류 로그 없음 |
| HTTP | 301 Redirect |
| HTTPS | 200 OK |
| 인증서 Timer | enabled, active |
| 서비스 기능 | 로그인, 상품 및 S3 이미지 조회, 전신 사진 등록, 체형 분석, 가상 피팅, 어울림 분석 |

실제 화면과 기능을 별도로 점검하며, 필요한 경우 운영 DB 마이그레이션 및 이전 데이터 유지 여부를 확인합니다.

### 17.3 운영 트러블슈팅

운영 환경에서 발생한 문제와 해결 과정은 [인프라 트러블슈팅 문서](../docs/infrastructure-troubleshooting.md)를 참고합니다.

### 17.4 데이터 및 보안 관리

- MySQL과 회원 전신 사진은 각각 Docker Named Volume을 유지합니다.
- 운영 서버에서 `docker compose down -v`를 실행하지 않습니다.
- 스키마 변경 전 DB 백업을 수행하고 복구 가능 여부를 확인합니다.
- 실제 `.env.prod`, DuckDNS 인증 토큰, SSL 개인 키, SSH 키 및 AWS 인증 정보를 Git에 등록하지 않습니다.
- 인증서는 EC2의 `/etc/letsencrypt`에서 관리하며 저장소나 Docker 이미지에 포함하지 않습니다.
- 운영 배포는 수동으로 진행하고 인증서 갱신만 자동화합니다.
