# http와 https 서버가 함께 쓰는 내용.
# 여기(server)에 적어야 이미지의 nginx.conf에 있는 기본 접속 기록(IP가 남는다)을 대신한다
access_log /var/log/nginx/access.log short;
error_log /var/log/nginx/error.log error;

# 주의: location 안에 add_header를 쓰면 여기 보안 헤더가 그 location에서 빠진다.
add_header X-Content-Type-Options nosniff always;
add_header Referrer-Policy strict-origin-when-cross-origin always;
add_header Content-Security-Policy "frame-ancestors 'none'" always;   # 다른 사이트가 이 사이트를 틀 안에 넣지 못하게
proxy_hide_header X-Content-Type-Options;   # 백엔드도 붙여서 두 번 나가지 않게

proxy_http_version 1.1;
proxy_set_header Connection "";
proxy_set_header Host $http_host;
# 사용자가 보낸 값은 버리고 새로 적는다. 백엔드는 이 값으로 https인지와 사용자 IP를 안다
proxy_set_header X-Forwarded-For $remote_addr;
proxy_set_header X-Forwarded-Proto $scheme;
proxy_set_header X-Forwarded-Host "";
proxy_set_header X-Forwarded-Port "";
proxy_set_header Forwarded "";

# 화면이 429를 받으면 안내 화면, /api는 안내 문장이 든 JSON (화면이 text를 보여준다)
error_page 429 /429.html;
location = /429.html {
    internal;
    root /etc/nginx/conf.d;
}
location = /429.json {
    internal;
    default_type application/json;
    charset utf-8;
    charset_types application/json;
    root /etc/nginx/conf.d;
}

location = /nginx-health {
    access_log off;
    return 204;
}

# 대소문자를 가리지 않는다(~*): Next.js도 /API/...를 백엔드로 넘겨서, 가리면 제한을 피해 갈 수 있다
location ~* ^/api/(consult|perfume-requests|feedback)/?$ {
    limit_req zone=write burst=20 nodelay;
    error_page 429 /429.json;
    proxy_pass http://backend;
}
location ~* ^/api/perfumes/[^/]+/views/?$ {
    limit_req zone=view burst=30 nodelay;
    error_page 429 /429.json;
    proxy_pass http://backend;
}
location ~* ^/api(/|$) {
    limit_req zone=general burst=100 nodelay;
    error_page 429 /429.json;
    proxy_pass http://backend;
}
location ~* ^/(oauth2|login/oauth2)(/|$) {
    limit_req zone=login burst=20 nodelay;
    proxy_pass http://backend;
}

# 줄인 사진은 처음 한 번 만드는 데 CPU를 쓴다. 다 만든 파일(_next/static, images, videos)은 제한하지 않는다
location /_next/image {
    limit_req zone=image burst=200 nodelay;
    proxy_pass http://frontend;
}
location ~ ^/(_next/static|images|videos)/ {
    proxy_pass http://frontend;
}
location / {
    limit_req zone=general burst=100 nodelay;
    proxy_pass http://frontend;
}
