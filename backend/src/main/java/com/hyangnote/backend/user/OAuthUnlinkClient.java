package com.hyangnote.backend.user;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

/** 회원 탈퇴 때 카카오·구글 쪽 앱 연결을 끊는다. 실패하면 예외를 던지고, 부르는 쪽이 처리한다. */
@Component
public class OAuthUnlinkClient {

    private final RestClient restClient = RestClient.create();

    public void unlink(User.Provider provider, String accessToken) {
        switch (provider) {
            // https://developers.kakao.com/docs/latest/ko/kakaologin/rest-api#unlink
            case KAKAO -> restClient.post()
                    .uri("https://kapi.kakao.com/v1/user/unlink")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve().toBodilessEntity();
            // https://developers.google.com/identity/protocols/oauth2/web-server#tokenrevoke
            case GOOGLE -> {
                LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
                form.add("token", accessToken);
                restClient.post()
                        .uri("https://oauth2.googleapis.com/revoke")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve().toBodilessEntity();
            }
        }
    }
}
