# 1. 빌드
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# 아래 값은 빌드할 때 화면과 설정에 박힌다. 바꾸면 이미지를 다시 만들어야 한다 (docker-compose.prod.yml의 build.args)
ARG BACKEND_URL
ARG SITE_URL
ARG CONTACT_EMAIL
ARG OPERATOR_NAME
ARG POLICY_DATE
RUN npm run build

# 2. 실행: standalone 서버와 정적 파일만
FROM node:24-alpine
WORKDIR /app
ENV NODE_ENV=production HOSTNAME=0.0.0.0 PORT=3000
# 줄인 사진을 .next/cache에 저장하므로 node 사용자가 쓸 수 있어야 한다
RUN chown node:node /app
USER node
COPY --from=build --chown=node:node /app/.next/standalone ./
COPY --from=build --chown=node:node /app/.next/static ./.next/static
COPY --from=build --chown=node:node /app/public ./public
EXPOSE 3000
CMD ["node", "server.js"]
