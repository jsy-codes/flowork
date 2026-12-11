package com.flowork.flowork.domain.user.service;

import com.flowork.flowork.domain.user.dto.auth.AuthResponse;
import com.flowork.flowork.security.jwt.JwtTokenProvider;
import com.flowork.flowork.security.jwt.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * 토큰 발급·회전·폐기.
 * - 재발급할 때마다 Refresh Token을 새로 주고, 쓴 토큰은 저장소에서 지운다 (회전)
 * - 서명은 유효한데 저장소에 없는 토큰이 오면 탈취 후 재사용으로 보고 그 유저의 Refresh Token을 모두 폐기한다
 * - 로그아웃은 Refresh Token을 폐기한다. Access Token은 stateless라 만료(30분)까지는 유효하다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthTokenService {

    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenStore refreshTokenStore;

    public AuthResponse issue(Long userId, String email) {
        String accessToken = jwtTokenProvider.generateAccessToken(userId, email);
        String refreshToken = jwtTokenProvider.generateRefreshToken(userId, email);
        refreshTokenStore.save(jwtTokenProvider.getTokenId(refreshToken), userId,
                Duration.ofMillis(jwtTokenProvider.getRefreshTokenExpMs()));
        return new AuthResponse(accessToken, refreshToken);
    }

    /** 유효하지 않거나 이미 쓴 토큰이면 empty (컨트롤러가 401로 응답) */
    public Optional<AuthResponse> rotate(String refreshToken) {
        if (!jwtTokenProvider.validateRefreshToken(refreshToken)) {
            return Optional.empty();
        }
        Long userId = jwtTokenProvider.getUserId(refreshToken);
        if (!refreshTokenStore.consume(jwtTokenProvider.getTokenId(refreshToken), userId)) {
            log.warn("Refresh Token 재사용 감지 - userId: {}, 모든 Refresh Token 폐기", userId);
            refreshTokenStore.revokeAll(userId);
            return Optional.empty();
        }
        return Optional.of(issue(userId, jwtTokenProvider.getEmail(refreshToken)));
    }

    public void logout(String refreshToken) {
        if (jwtTokenProvider.validateRefreshToken(refreshToken)) {
            refreshTokenStore.consume(jwtTokenProvider.getTokenId(refreshToken),
                    jwtTokenProvider.getUserId(refreshToken));
        }
    }
}
