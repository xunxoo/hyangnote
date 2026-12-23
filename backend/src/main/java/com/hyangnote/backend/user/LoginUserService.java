package com.hyangnote.backend.user;

import java.util.List;
import java.util.Map;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 간편 로그인 직후 호출된다. 카카오·구글에서 받은 회원 번호와 닉네임으로 회원을 찾거나 새로 만든다.
 * 세션에는 우리 회원 id(userId)와 권한만 남기고, 카카오·구글이 준 다른 정보는 버린다.
 */
@Service
public class LoginUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    /** 세션의 로그인 정보에서 우리 회원 id를 꺼낼 때 쓰는 이름. 로그인한 사람의 이름(getName)도 이 값이다. */
    public static final String USER_ID = "userId";
    private static final String DEFAULT_NICKNAME = "회원";
    private static final int NICKNAME_MAX = 100;

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate = new DefaultOAuth2UserService();
    private final UserRepository userRepository;

    public LoginUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User external = delegate.loadUser(request);
        User.Provider provider = User.Provider.valueOf(
                request.getClientRegistration().getRegistrationId().toUpperCase());
        User user = saveOrUpdate(provider, external.getName(), nickname(provider, external.getAttributes()));
        return new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())),
                Map.of(USER_ID, user.getId()), USER_ID);
    }

    /** 지금 DB에서 관리자인지. 세션에 남은 권한은 로그인할 때 값이라 관리자 요청마다 이것으로 다시 본다. */
    public boolean isAdmin(Long userId) {
        return userRepository.existsByIdAndRole(userId, User.Role.ADMIN);
    }

    /** 같은 서비스 + 같은 회원 번호면 같은 사람. 닉네임은 로그인할 때마다 최신 값으로 바꾼다. */
    @Transactional
    public User saveOrUpdate(User.Provider provider, String providerId, String nickname) {
        User user = userRepository.findByProviderAndProviderId(provider, providerId)
                .orElseGet(() -> userRepository.save(new User(provider, providerId, nickname)));
        user.changeNickname(nickname);
        return user;
    }

    /** 카카오: kakao_account.profile.nickname (없으면 properties.nickname), 구글: name. 둘 다 없으면 "회원". */
    @SuppressWarnings("unchecked")
    static String nickname(User.Provider provider, Map<String, Object> attributes) {
        Object value = switch (provider) {
            case KAKAO -> {
                Map<String, Object> account = (Map<String, Object>) attributes.getOrDefault("kakao_account", Map.of());
                Map<String, Object> profile = (Map<String, Object>) account.getOrDefault("profile", Map.of());
                Map<String, Object> properties = (Map<String, Object>) attributes.getOrDefault("properties", Map.of());
                yield profile.getOrDefault("nickname", properties.get("nickname"));
            }
            case GOOGLE -> attributes.get("name");
        };
        String nickname = value == null || value.toString().isBlank() ? DEFAULT_NICKNAME : value.toString().strip();
        return nickname.length() > NICKNAME_MAX ? nickname.substring(0, NICKNAME_MAX) : nickname;
    }
}
