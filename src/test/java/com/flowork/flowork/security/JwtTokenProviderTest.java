package com.flowork.flowork.security;

import com.flowork.flowork.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Spring 컨텍스트 없이 JWT 발급·검증 규칙만 검증하는 단위 테스트 */
class JwtTokenProviderTest {

    private static final String SECRET = "flowork-secret-key-32-characters";

    private final JwtTokenProvider provider = new JwtTokenProvider(SECRET, 60_000, 120_000);

    @Test
    @DisplayName("Access Token은 access 검증만, Refresh Token은 refresh 검증만 통과한다")
    void tokenTypesAreNotInterchangeable() {
        String access = provider.generateAccessToken(1L, "a@test.com");
        String refresh = provider.generateRefreshToken(1L, "a@test.com");

        assertThat(provider.validateAccessToken(access)).isTrue();
        assertThat(provider.validateRefreshToken(access)).isFalse();

        assertThat(provider.validateRefreshToken(refresh)).isTrue();
        assertThat(provider.validateAccessToken(refresh)).isFalse();
    }

    @Test
    @DisplayName("토큰에서 userId와 email을 꺼낼 수 있다")
    void readsClaims() {
        String token = provider.generateAccessToken(42L, "me@test.com");

        assertThat(provider.getUserId(token)).isEqualTo(42L);
        assertThat(provider.getEmail(token)).isEqualTo("me@test.com");
    }

    @Test
    @DisplayName("만료된 토큰은 거부된다")
    void rejectsExpiredToken() {
        JwtTokenProvider expired = new JwtTokenProvider(SECRET, -1_000, -1_000);

        assertThat(provider.validateAccessToken(expired.generateAccessToken(1L, "a@test.com"))).isFalse();
        assertThat(provider.validateRefreshToken(expired.generateRefreshToken(1L, "a@test.com"))).isFalse();
    }

    @Test
    @DisplayName("다른 키로 서명한 토큰, 깨진 문자열, 빈 문자열은 거부된다")
    void rejectsForgedOrMalformedToken() {
        JwtTokenProvider other = new JwtTokenProvider("another-secret-key-32-characters!", 60_000, 60_000);

        assertThat(provider.validateAccessToken(other.generateAccessToken(1L, "a@test.com"))).isFalse();
        assertThat(provider.validateAccessToken("not.a.jwt")).isFalse();
        assertThat(provider.validateAccessToken("")).isFalse();
    }
}
