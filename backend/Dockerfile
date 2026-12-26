# 1. 빌드: jar를 만들고, 라이브러리와 우리 코드를 다른 층으로 나눈다 (코드만 바뀌면 작은 층만 새로 만든다)
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY gradlew build.gradle settings.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --configuration runtimeClasspath --no-daemon -q > /dev/null
COPY src src
RUN ./gradlew bootJar --no-daemon -q && java -Djarmode=tools -jar build/libs/*-SNAPSHOT.jar extract --layers --launcher --destination out

# 2. 실행: JRE와 앱만
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN adduser -S -H app
COPY --from=build /app/out/dependencies/ /app/out/spring-boot-loader/ /app/out/snapshot-dependencies/ ./
COPY --from=build /app/out/application/ ./
USER app
EXPOSE 8080
# 힙은 컨테이너 메모리(docker-compose.prod.yml의 mem_limit)의 절반까지. 나머지는 클래스, 스레드 등이 쓴다
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
