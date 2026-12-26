#!/bin/sh
# nginx 설정 검사. 가짜 백엔드와 가짜 인증서로 진짜 nginx를 띄워 본다. 실행: sh nginx/test.sh (Docker 필요)
set -eu
export MSYS_NO_PATHCONV=1   # 윈도우 Git Bash에서도 되게

cd "$(dirname "$0")/.."
image=nginx:1.30-alpine
name=hyangnote-nginx-test-$$
certs=$(mktemp -d .nginx-test-XXXXXX)

cleanup() {
    docker rm -f "$name-app" "$name-https" "$name-http" > /dev/null 2>&1 || true
    docker network rm "$name" > /dev/null 2>&1 || true
    rm -rf "$certs"
}
trap cleanup EXIT

check() {   # 이름, 기대한 값, 실제 값
    if [ "$2" != "$3" ]; then
        echo "실패: $1 (기대: $2, 실제: $3)"
        exit 1
    fi
    echo "통과: $1"
}

start() {   # 컨테이너 이름, /etc/letsencrypt에 넣을 폴더
    docker run -d --name "$1" --network "$name" -e SITE_URL=https://test.local \
        -v "$PWD/nginx:/etc/nginx/conf.d:ro" \
        -v "$PWD/nginx/40-hyangnote.sh:/docker-entrypoint.d/40-hyangnote.sh:ro" \
        -v "$2:/etc/letsencrypt:ro" "$image" > /dev/null
    docker exec "$1" curl -s --retry 20 --retry-delay 1 --retry-connrefused -o /dev/null http://127.0.0.1/nginx-health \
        || { docker logs "$1"; exit 1; }
}

mkdir -p "$certs/live/test.local" "$certs/empty"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=test.local \
    -keyout "$certs/live/test.local/privkey.pem" -out "$certs/live/test.local/fullchain.pem" 2> /dev/null

docker network create "$name" > /dev/null
# 포트와 X-Forwarded-For, X-Forwarded-Proto를 그대로 돌려주는 가짜 백엔드(8080)와 프론트(3000)
docker run -d --name "$name-app" --network "$name" --network-alias backend --network-alias frontend "$image" sh -c \
    'echo "server { listen 8080; listen 3000; location / { return 200 \"\$server_port \$http_x_forwarded_for \$http_x_forwarded_proto\"; } }" > /etc/nginx/conf.d/default.conf; exec nginx -g "daemon off;"' > /dev/null

start "$name-https" "$PWD/$certs"
check "/api는 백엔드로 가고, 꾸민 X-Forwarded-For는 실제 접속 IP로 바뀐다" "8080 127.0.0.1 https" \
    "$(docker exec "$name-https" curl -sk --retry 5 --retry-all-errors -f -H 'X-Forwarded-For: 1.2.3.4' https://127.0.0.1/api/perfumes)"
check "화면은 프론트로 간다" "3000 127.0.0.1 https" \
    "$(docker exec "$name-https" curl -sk https://127.0.0.1/perfumes)"
check "http는 https로 보낸다" "301 https://test.local/perfumes?q=a" \
    "$(docker exec "$name-https" curl -s -o /dev/null -w '%{http_code} %{redirect_url}' 'http://127.0.0.1/perfumes?q=a')"
check "향 상담을 짧은 시간에 너무 많이 부르면 막는다" "429" \
    "$(docker exec "$name-https" sh -c 'for i in $(seq 25); do curl -sk -o /dev/null -w "%{http_code}\n" https://127.0.0.1/api/consult; done | tail -1')"

start "$name-http" "$PWD/$certs/empty"
check "인증서가 없으면 http로 켜진다" "3000 127.0.0.1 http" \
    "$(docker exec "$name-http" curl -s --retry 5 --retry-all-errors -f http://127.0.0.1/)"
