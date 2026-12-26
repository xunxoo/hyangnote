#!/bin/sh
# nginx 컨테이너가 켜질 때 실행된다. SITE_URL의 인증서가 있으면 https 설정, 없으면 http 설정을 고른다.
set -eu

export DOMAIN="${SITE_URL#*://}"

if [ -f "/etc/letsencrypt/live/$DOMAIN/fullchain.pem" ]; then
    site=https
else
    site=http
    echo "$DOMAIN 인증서가 없어 http로 켠다. 인증서를 받은 뒤 nginx를 다시 켠다 (docs/setup.md)"
fi

envsubst '$DOMAIN' < "/etc/nginx/conf.d/$site.conf.template" > /etc/nginx/server.conf
