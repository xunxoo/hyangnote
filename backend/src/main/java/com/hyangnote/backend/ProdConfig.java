package com.hyangnote.backend;

import java.util.List;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/** 배포(prod)에서는 application.yml의 로컬 기본값으로 뜨지 않게, 필요한 환경변수가 비어 있으면 시작을 멈춘다. */
@Configuration
@Profile("prod")
class ProdConfig {

    static final List<String> REQUIRED = List.of("DB_URL", "DB_USERNAME", "DB_PASSWORD", "FRONTEND_URL",
            "KAKAO_CLIENT_ID", "KAKAO_CLIENT_SECRET", "GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET", "GEMINI_API_KEY");

    /** DB에 접속하기 전에(다른 빈보다 먼저) 확인한다. */
    @Bean
    static BeanFactoryPostProcessor requiredSettings(Environment env) {
        List<String> missing = REQUIRED.stream().filter(name -> !StringUtils.hasText(env.getProperty(name))).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("배포에 필요한 환경변수가 없습니다: " + String.join(", ", missing));
        }
        return beanFactory -> { };
    }
}
