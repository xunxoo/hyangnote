package com.hyangnote.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClientException;

import com.hyangnote.backend.PostgresTestContainer;

/** 테스트용 PostgreSQL(Testcontainers)에서 회원 저장·탈퇴를 확인한다. 카카오·구글 호출은 가짜(mock). */
@DataJpaTest
@ImportTestcontainers(PostgresTestContainer.class)
@Import({ UserService.class, LoginUserService.class })
class UserServiceTest {

    @Autowired UserService userService;
    @Autowired LoginUserService loginUserService;
    @Autowired UserRepository userRepository;
    @MockitoBean OAuth2AuthorizedClientService authorizedClientService;
    @MockitoBean OAuthUnlinkClient unlinkClient;

    @Test
    void 같은_서비스_같은_회원_번호는_한_명이고_닉네임은_최신으로() {
        User first = loginUserService.saveOrUpdate(User.Provider.KAKAO, "123", "처음");
        User again = loginUserService.saveOrUpdate(User.Provider.KAKAO, "123", "바뀐 닉네임");
        loginUserService.saveOrUpdate(User.Provider.GOOGLE, "123", "구글 사람"); // 회원 번호가 같아도 서비스가 다르면 다른 사람

        assertThat(again.getId()).isEqualTo(first.getId());
        assertThat(again.getNickname()).isEqualTo("바뀐 닉네임");
        assertThat(again.getRole()).isEqualTo(User.Role.USER);
        assertThat(userRepository.count()).isEqualTo(2);
    }

    @Test
    void 탈퇴하면_연결을_끊고_회원을_지운다() {
        User user = loginUserService.saveOrUpdate(User.Provider.KAKAO, "123", "향기");
        String principal = user.getId().toString();
        OAuth2AuthorizedClient client = client("access-token");
        given(authorizedClientService.loadAuthorizedClient("kakao", principal)).willReturn(client);

        userService.withdraw(user.getId(), "kakao", principal);

        verify(unlinkClient).unlink(User.Provider.KAKAO, "access-token");
        verify(authorizedClientService).removeAuthorizedClient("kakao", principal);
        assertThat(userRepository.findById(user.getId())).isEmpty();
    }

    @Test
    void 연결_끊기가_실패하거나_토큰이_없어도_회원은_지운다() {
        User a = loginUserService.saveOrUpdate(User.Provider.GOOGLE, "a", "에이");
        OAuth2AuthorizedClient client = client("t");
        given(authorizedClientService.loadAuthorizedClient("google", "1")).willReturn(client);
        willThrow(new RestClientException("구글 응답 없음")).given(unlinkClient).unlink(any(), anyString());
        userService.withdraw(a.getId(), "google", "1");
        assertThat(userRepository.findById(a.getId())).isEmpty();

        User b = loginUserService.saveOrUpdate(User.Provider.KAKAO, "b", "비"); // 서버를 다시 켜서 토큰이 없는 경우
        userService.withdraw(b.getId(), "kakao", "2");
        verify(unlinkClient, never()).unlink(User.Provider.KAKAO, "t");
        assertThat(userRepository.findById(b.getId())).isEmpty();
    }

    @Test
    void 닉네임은_카카오_구글_응답에서_꺼내고_없으면_회원() {
        assertThat(LoginUserService.nickname(User.Provider.KAKAO,
                Map.of("id", 1, "kakao_account", Map.of("profile", Map.of("nickname", "카카오닉"))))).isEqualTo("카카오닉");
        assertThat(LoginUserService.nickname(User.Provider.KAKAO,
                Map.of("id", 1, "properties", Map.of("nickname", "옛방식")))).isEqualTo("옛방식");
        assertThat(LoginUserService.nickname(User.Provider.GOOGLE, Map.of("sub", "1", "name", " 구글 이름 "))).isEqualTo("구글 이름");
        assertThat(LoginUserService.nickname(User.Provider.GOOGLE, Map.of("sub", "1"))).isEqualTo("회원");
    }

    private static OAuth2AuthorizedClient client(String token) {
        OAuth2AuthorizedClient client = mock(OAuth2AuthorizedClient.class);
        given(client.getAccessToken()).willReturn(new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, token,
                Instant.now(), Instant.now().plusSeconds(60)));
        return client;
    }
}
