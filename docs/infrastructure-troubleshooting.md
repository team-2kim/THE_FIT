# THE FIT 인프라 트러블슈팅

> 기록 기준: 2026-12-22  
> 대상: THE_FIT / THE_FIT_AI 로컬 Docker 검증, AWS EC2 운영 배포 및 HTTPS 구축

배포 및 운영 환경 구성 과정에서 발생한 문제를 기록한다. 증상과 확인된 원인, 해결 과정, 검증 결과를 구분하며, 원인이 확정되지 않았거나 최종 확인이 남은 항목은 완료로 처리하지 않는다.

- [인프라 아키텍처](infrastructure-architecture.md)
- [환경 구성 및 운영 배포 가이드](../infra/README.md)

## 1. 주요 사례

| 구분 | 문제 | 상태 |
| --- | --- | --- |
| 네트워크 | EC2 SSH 접속 타임아웃 | 우회 해결 / 원인 미확정 |
| 백엔드 | Spring Boot 컨테이너 실행 실패 | 해결 |
| AWS S3 | 상품 이미지 조회 실패 | 로컬 해결 / 운영 재검증 필요 |
| 파일 저장 | 회원 전신 사진 업로드 실패 | 로컬 해결 / 운영 재검증 필요 |
| 데이터 영속성 | 컨테이너 재생성 후 회원 이미지 유지 | 로컬 검증 완료 |
| AI 연동 | 가상 피팅 API 503 응답 | 설정 누락 확인 / 재검증 필요 |
| HTTPS | 인증서 검증 경로에서 Vue HTML 반환 | 해결 |
| HTTPS | Certbot 인증서 조회 결과 없음 | 해결 |
| HTTPS | 자동 갱신 테스트의 error output 메시지 | 모의 갱신 및 Reload 확인 |

## 2. EC2 SSH 연결 타임아웃

### 문제 상황

SSAFY 네트워크에서 Windows PowerShell을 이용해 EC2에 SSH로 접속할 때 타임아웃이 발생하였다.

```text
ssh: connect to host [EC2_PUBLIC_IP] port 22: Connection timed out
```

### 원인 분석

SSH 인증 과정에 진입하기 전 연결 자체가 실패한 상태였다. Security Group, 공인 IP, 서브넷의 인터넷 연결 및 클라이언트 네트워크의 아웃바운드 정책을 점검 대상으로 판단하였다.

SSAFY 네트워크 보안 정책의 영향을 받을 가능성이 있었으나 실제 방화벽 차단 여부를 확정하지는 못했다. PC를 해당 네트워크에서 분리할 수 없는 조건도 있었다.

### 해결 방법

SSH 접근 허용 범위를 무조건 확대하는 대신 AWS Systems Manager Session Manager를 이용해 EC2 터미널에 접근하였다.

### 검증 결과

두 EC2에 접속하여 OS, CPU·메모리, 스토리지 등의 구성과 Git 및 Docker 실행 환경을 확인하였다. 이후 수동 배포를 해당 터미널에서 진행하였다.

직접 SSH 타임아웃의 근본 원인은 미확정 상태이며 Session Manager를 운영 접속 경로로 사용하였다.

## 3. Spring Boot 컨테이너 실행 실패

### 문제 상황

로컬 Docker 운영 구성 검증 중 백엔드 컨테이너가 반복 재시작되었다. Spring Boot 로그에 다음 오류가 출력되었다.

```text
APPLICATION FAILED TO START

Config data resource 'file [../infra/.env]'
via location 'file:../infra/.env[.properties]' does not exist
```

### 원인 분석

개발 환경의 Spring Boot는 `backend` 디렉터리를 기준으로 `../infra/.env`를 직접 읽도록 설정되어 있었다.

반면 Docker 런타임은 `/app`에서 JAR를 실행하며, 실제 운영 환경변수는 Compose의 `env_file`을 통해 주입한다. 로컬 파일 경로에 대한 필수 의존성 때문에 컨테이너 시작 시 설정 파일을 찾지 못했다.

### 해결 방법

환경변수 파일을 이미지에 포함하는 대신 로컬 설정 파일 import를 선택적으로 처리하고, 운영 환경에서는 `.env.prod`를 Compose로 주입하도록 구성하였다.

```properties
spring.config.import=optional:file:../infra/.env[.properties]
```

```yaml
services:
  backend:
    env_file:
      - .env.prod
```

### 검증 결과

- 로컬 컨테이너에서 Spring Boot 실행 성공
- MySQL 연결 및 Flyway V1~V11 마이그레이션 완료
- EC2에서도 Spring Boot 정상 기동 및 DB 연결 확인

필수 환경변수를 임의 기본값으로 채우거나 실제 비밀정보를 이미지에 복사하지 않도록 한다.

## 4. 상품 S3 이미지 조회 실패

### 문제 상황

개발 DB의 상품 데이터를 가져온 후 상품 목록에서 이미지가 표시되지 않았다. 브라우저의 이미지 요청은 Amazon S3에서 HTTP 400 응답을 받았다.

```text
HTTP 400 Bad Request
Content-Type: application/xml
Server: AmazonS3
```

### 원인 분석

상품 정보 조회와 S3 객체 조회는 서로 다른 요청이므로, DB 데이터가 정상이어도 이미지 인증이나 Presigned URL에 문제가 있으면 화면에 이미지가 나타나지 않을 수 있다.

다음 항목을 확인하였다.

- DB의 `product_images.image_url` 컬럼에 S3 객체 키가 저장되는 방식
- 백엔드 `S3Config`의 AWS 자격 증명 선택 구조
- 로컬 AWS CLI 로그인에서 발급받은 임시 자격 증명
- 컨테이너의 Presigned URL 생성 및 이미지 조회 결과

`S3_PROFILE`이 설정된 경우 ProfileCredentialsProvider를 사용하고, 비어 있으면 DefaultCredentialsProvider를 사용하도록 구현되어 있었다. 로컬 프로필 사용 여부와 임시 자격 증명 전달 상태를 점검하였다. HTTP 400 응답만으로 S3 오류의 세부 원인을 단정하지 않는다.

### 해결 방법

로컬 Docker 검증 시에는 임시 AWS 자격 증명 세 가지를 함께 전달하도록 구성하였다.

```powershell
$awsCredentials = aws configure export-credentials --profile thefit --format process | ConvertFrom-Json
$env:AWS_ACCESS_KEY_ID = $awsCredentials.AccessKeyId
$env:AWS_SECRET_ACCESS_KEY = $awsCredentials.SecretAccessKey
$env:AWS_SESSION_TOKEN = $awsCredentials.SessionToken
```

운영 EC2는 로컬 프로필이나 임시 자격 증명 복사에 의존하지 않도록 별도 구성한다.

- `S3_PROFILE` 공란
- EC2 IAM Role을 사용하는 DefaultCredentialsProvider
- 대상 리전 및 실제 객체 키 확인
- 로컬 전용 `compose.local.yaml`은 EC2 배포에 사용하지 않음

### 검증 결과

로컬에서 상품 이미지가 표시되는 것을 확인하였다. EC2에서는 STS 역할 인증 및 상품 S3 버킷 목록 조회를 확인하였다.

운영 환경의 브라우저 이미지 조회까지는 추가 검증 대상으로 남긴다. 실제 자격 증명 값 또는 서명된 URL은 로그 및 문서에 기록하지 않는다.

## 5. 회원 전신 사진 업로드 실패

### 문제 상황

로컬 Docker 환경에서 JPEG/JPG 전신 사진을 등록할 때 다음 오류가 발생하였다.

```json
{
  "success": false,
  "error": {
    "code": "IMAGE_STORAGE_ERROR",
    "message": "이미지 파일 처리 중 오류가 발생했습니다."
  }
}
```

### 원인 분석

파일 확장자만으로 원인을 판단하지 않고 컨테이너 실행 사용자 및 저장 경로의 권한을 확인하였다.

```bash
docker exec the-fit-backend sh -c 'whoami; pwd; ls -ld /app; ls -ld /app/uploads'
docker exec the-fit-backend sh -c 'test -w /app && echo writable || echo not-writable'
```

확인 결과:

```text
appuser
/app
drwxr-xr-x 1 root root ... /app
ls: cannot access '/app/uploads': No such file or directory
not-writable
```

Spring Boot는 권한이 제한된 `appuser`로 실행되고 있었으며, 사용자가 쓰기 가능한 업로드 디렉터리가 준비되어 있지 않았다.

### 해결 방법

컨테이너 전체를 root로 실행하거나 `/app` 전체의 권한을 완화하지 않고, 회원 이미지 저장에 필요한 디렉터리만 생성하고 실행 사용자에게 필요한 쓰기 권한을 부여하도록 Docker 실행 구성을 수정하였다.

### 검증 결과

로컬 웹 화면에서 전신 사진 등록 성공을 확인하였다. EC2에서는 사진 등록 및 조회를 다시 확인해야 한다.

## 6. 컨테이너 재생성 시 회원 이미지 영속성

### 문제 상황

업로드 오류를 해결한 뒤, 컨테이너 내부 파일이 컨테이너 삭제·재생성 시 유실될 수 있다는 문제가 남았다.

### 원인 분석

사진 파일은 S3 상품 이미지와 달리 현재 백엔드의 로컬 파일 저장 경로를 사용한다. 컨테이너의 쓰기 레이어에만 저장하면 새 컨테이너로 교체될 때 이전 파일이 유지되지 않을 수 있다.

### 해결 방법

Docker Named Volume을 회원 이미지 저장 디렉터리에 연결하여 파일 생명주기를 컨테이너와 분리하였다.

```yaml
services:
  backend:
    volumes:
      - member_images:/app/uploads/member-images

volumes:
  member_images:
```

MySQL 볼륨도 별도로 유지하도록 구성하였다.

### 검증 결과

로컬 백엔드 컨테이너 재생성 이후 기존 전신 사진이 유지되는 것을 확인하였다. 로컬 AWS 임시 인증 정보가 만료되었거나 주입되지 않아 Compose 설정 검증이 실패할 수 있으므로 재생성 전 환경변수도 확인한다.

Named Volume은 EC2 및 EBS 장애에 대한 백업을 대체하지 않으며, 운영에서는 DB와 회원 이미지의 별도 백업이 필요하다.

## 7. 운영 가상 피팅 API 503 응답

### 문제 상황

EC2 운영 환경에서 체형 분석 요청은 성공하였으나 가상 피팅 요청은 실패하였다.

백엔드 로그:

```text
가상 피팅 AI 서버 오류 응답. status=503, errorCode=VIRTUAL_FITTING_UNAVAILABLE
```

AI 서버 로그:

```text
POST /internal/v1/body-analyses HTTP/1.1 200 OK
POST /internal/v1/virtual-fittings HTTP/1.1 503 Service Unavailable
```

### 원인 분석

두 EC2 간의 내부 API 요청이 AI 서버에 도달했으며 AI 서버가 직접 503 응답을 반환하였다. 따라서 Security Group이나 VPC 통신 실패보다는 AI 서버의 기능별 환경변수 또는 외부 API 연동 설정을 우선 점검하였다.

가상 피팅에는 `GMS_API_KEY`가 사용되며, 확인 과정에서 해당 설정값이 비어 있다는 사실을 확인하였다.

### 해결 방법

AI 서버의 운영 환경변수 파일에 유효한 GMS 키를 설정하고 AI 컨테이너를 재생성하는 방향으로 조치한다. 실제 비밀 키는 화면이나 로그에 출력하지 않는다.

```bash
cd ~/apps/THE_FIT_AI

nano .env.prod

docker compose --env-file .env.prod     -f compose.prod.yaml     up -d --no-build --force-recreate
```

### 검증 결과

GMS 설정 누락까지 확인하였다. 키 등록 후 가상 피팅 재요청이 성공했는지는 기록에 없으므로 해결 완료로 처리하지 않는다.

재검증 시 외부 API 한도·키 유효성, 서비스 토큰, AI 로그, 결과 이미지 저장까지 확인한다.

## 8. SSL 검증 경로에서 Vue HTML 반환

### 문제 상황

DuckDNS 도메인 연결 후 Let's Encrypt 인증서 발급용 테스트 경로를 호출하였으나 테스트 문자열 대신 Vue의 `index.html`이 출력되었다.

```powershell
curl.exe http://thefit.duckdns.org/.well-known/acme-challenge/test.txt
```

### 원인 분석

EC2 호스트에는 테스트 파일이 존재했지만 Nginx 컨테이너에서는 동일한 경로에 파일 또는 디렉터리가 존재하지 않았다.

```bash
ls -la /var/www/certbot/.well-known/acme-challenge/

docker exec the-fit-frontend ls -la     /usr/share/nginx/html/.well-known/acme-challenge/
```

```text
ls: /usr/share/nginx/html/.well-known/acme-challenge/: No such file or directory
```

인증서 검증용 호스트 디렉터리가 Nginx 컨테이너에 연결되지 않았고, 기존 SPA 라우팅의 `try_files $uri $uri/ /index.html;`에 의해 Vue 페이지가 대신 반환되고 있었다.

### 해결 방법

HTTPS 전용 Compose 설정에 ACME Challenge 경로를 읽기 전용으로 연결하고, 기본 운영 Compose와 함께 프론트엔드 컨테이너를 재생성하였다.

```yaml
services:
  frontend:
    volumes:
      - /var/www/certbot/.well-known/acme-challenge:/usr/share/nginx/html/.well-known/acme-challenge:ro
```

```bash
docker compose --env-file .env.prod     -f compose.prod.yaml -f compose.https.yaml     up -d --no-deps --no-build --force-recreate frontend
```

HTTPS 최종 설정에서는 ACME 경로를 SPA fallback 및 HTTPS 리다이렉트에서 제외하였다.

```nginx
location ^~ /.well-known/acme-challenge/ {
    root /usr/share/nginx/html;
    try_files $uri =404;
}
```

### 검증 결과

검증 경로 문제를 해결한 후 Let's Encrypt 인증서를 발급받았다. 자동 갱신 테스트에서도 HTTP 인증 검증이 성공하였다.

이후 운영 배포에서는 HTTPS 전용 Compose 파일을 누락하지 않도록 배포 가이드를 수정하였다.

## 9. 인증서 자동 갱신 시 error output 메시지

### 문제 상황

Certbot의 모의 갱신 및 Deploy Hook 실행 테스트에서 `error output`이라는 문구가 출력되었다.

```bash
sudo certbot renew --dry-run --run-deploy-hooks
```

```text
Hook 'deploy-hook' ran with error output:
 nginx: the configuration file /etc/nginx/nginx.conf syntax is ok
 nginx: configuration file /etc/nginx/nginx.conf test is successful
 [notice] signal process started

Congratulations, all simulated renewals succeeded
```

### 원인 분석

Nginx가 설정 확인 및 Reload 관련 정상 메시지를 stderr로 출력하여 Certbot이 해당 출력을 error output으로 표기하였다. 메시지의 내용은 정상 설정 검사 및 Reload 신호 전달이며, 모의 갱신 결과도 성공이었다.

### 해결 방법

별도의 오류 수정은 필요하지 않았다. 문자열에 `error`가 있다는 사실만으로 실패라고 판단하지 않고 명령 실행 결과와 실제 로그 내용을 함께 확인하였다.

Deploy Hook은 인증서 갱신에 성공한 뒤 Nginx 설정 검사 및 Reload를 수행하도록 유지하였다.

```sh
#!/bin/sh
set -eu

if [ "${RENEWED_LINEAGE:-}" = "/etc/letsencrypt/live/thefit.duckdns.org" ]; then
    /usr/bin/docker exec the-fit-frontend nginx -t
    /usr/bin/docker exec the-fit-frontend nginx -s reload
fi
```

### 검증 결과

인증서 모의 갱신, Nginx 설정 검사 및 Reload 신호 전달을 확인하였다. 실제 만료 시점의 자동 갱신을 직접 수행한 것은 아니며, Timer의 활성 상태 및 주기적 운영 로그 확인은 별도 운영 점검 항목으로 유지한다.

## 10. 운영 점검 및 재발 방지

- 배포 전 `.env.prod`와 Compose 설정을 검증하고 비밀 값이 출력되는 전체 렌더링은 공유하지 않는다.
- 애플리케이션 기동 여부와 실제 기능 성공을 구분하여 확인한다.
- 웹·백엔드·AI 서버 로그를 비교하여 네트워크 문제와 애플리케이션 문제를 구분한다.
- 운영 재배포 시 `compose.prod.yaml`과 `compose.https.yaml`을 함께 지정한다.
- 인증서 갱신을 위해 HTTP 80 포트와 ACME Challenge 경로를 유지한다.
- 볼륨 삭제 명령을 운영 서버에서 실행하지 않으며, DB와 로컬 사용자 이미지의 별도 백업을 구성한다.
- 미확정 원인과 추가 검증이 필요한 항목은 결과 확인 후 문서를 업데이트한다.
