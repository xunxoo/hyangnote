package com.hyangnote.backend.user;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    /** id는 응답에 넣지 않는다 (화면에 필요 없음). provider는 kakao / google. preferredGender: 찾는 향수, 고른 적 없으면 null */
    public record MeResponse(String provider, String nickname, String role, Instant createdAt,
            PreferredGender preferredGender) {
        static MeResponse from(User u) {
            return new MeResponse(u.getProvider().name().toLowerCase(), u.getNickname(), u.getRole().name(),
                    u.getCreatedAt(), u.getPreferredGender());
        }
    }

    private final UserRepository userRepository;
    private final OAuth2AuthorizedClientService authorizedClientService;
    private final OAuthUnlinkClient unlinkClient;

    public UserService(UserRepository userRepository, OAuth2AuthorizedClientService authorizedClientService,
            OAuthUnlinkClient unlinkClient) {
        this.userRepository = userRepository;
        this.authorizedClientService = authorizedClientService;
        this.unlinkClient = unlinkClient;
    }

    /** 세션은 살아 있는데 회원이 지워진 경우(다른 기기에서 탈퇴 등)도 로그인 안 한 것으로 본다. */
    @Transactional(readOnly = true)
    public MeResponse me(Long userId) {
        return userRepository.findById(userId).map(MeResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** 찾는 향수를 정한다. ifEmpty면 고른 적 없을 때만 (로그인 전에 브라우저에서 고른 값을 옮길 때). */
    @Transactional
    public void choosePreferredGender(Long userId, PreferredGender gender, boolean ifEmpty) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!ifEmpty || user.getPreferredGender() == null) {
            user.choosePreferredGender(gender);
        }
    }

    /**
     * 회원 탈퇴: 카카오·구글 연결 끊기를 시도하고, 회원 정보를 지운다.
     * 연결 끊기는 로그인 때 받은 토큰이 서버 메모리에 있을 때만 된다 (서버를 다시 켰거나 토큰이 만료되면 건너뛴다).
     * 연결 끊기가 실패해도 우리 쪽 회원 정보는 지운다.
     */
    @Transactional
    public void withdraw(Long userId, String registrationId, String principalName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        OAuth2AuthorizedClient client = authorizedClientService.loadAuthorizedClient(registrationId, principalName);
        if (client == null) {
            log.info("회원 {} 탈퇴: 저장된 토큰이 없어 {} 연결 끊기를 건너뜀", userId, registrationId);
        } else {
            try {
                unlinkClient.unlink(user.getProvider(), client.getAccessToken().getTokenValue());
            } catch (RuntimeException e) {
                log.warn("회원 {} 탈퇴: {} 연결 끊기 실패 (회원 정보는 지움): {}", userId, registrationId, e.getMessage());
            }
            authorizedClientService.removeAuthorizedClient(registrationId, principalName);
        }
        userRepository.delete(user);
    }
}
