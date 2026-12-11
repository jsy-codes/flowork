package com.flowork.flowork.security.jwt;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Component
public class JwtTokenProvider {

    private static final String CLAIM_TYPE = "type";
    private static final String TYPE_ACCESS = "access";
    private static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long accessTokenExpMs;
    private final long refreshTokenExpMs;

    public JwtTokenProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-expiration-ms}") long accessTokenExpMs,
            @Value("${jwt.refresh-token-expiration-ms}") long refreshTokenExpMs
    ) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes());
        this.accessTokenExpMs = accessTokenExpMs;
        this.refreshTokenExpMs = refreshTokenExpMs;
    }

    public String generateAccessToken(Long userId, String email) {
        return buildToken(userId, email, accessTokenExpMs, TYPE_ACCESS);
    }

    /** Refresh Token에는 jti(고유 id)를 넣어 서버 저장소에서 한 장씩 회전·폐기할 수 있게 한다. */
    public String generateRefreshToken(Long userId, String email) {
        return buildToken(userId, email, refreshTokenExpMs, TYPE_REFRESH);
    }

    public long getRefreshTokenExpMs() {
        return refreshTokenExpMs;
    }

    public String getTokenId(String token) {
        return getClaims(token).getId();
    }

    private String buildToken(Long userId, String email, long expMs, String type) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(userId))   // 0.12.x: setSubject =>subject
                .claim("email", email)
                .claim(CLAIM_TYPE, type)
                .issuedAt(now)                     // 0.12.x: setIssuedAt =>issuedAt
                .expiration(new Date(now.getTime() + expMs)) // 0.12.x: setExpiration=> expiration
                .signWith(key)                     // 0.12.x: key만 넘기면 알고리즘 자동
                .compact();
    }

    public Long getUserId(String token) {
        return Long.parseLong(getClaims(token).getSubject());
    }

    public String getEmail(String token) {
        return getClaims(token).get("email", String.class);
    }

    public boolean validateToken(String token) {
        try {
            getClaims(token);
            return true;
        } catch (ExpiredJwtException e) {
            log.warn("만료된 JWT: {}", e.getMessage());
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("유효하지 않은 JWT: {}", e.getMessage());
        }
        return false;
    }

    /** API 인증·WebSocket 연결에는 Access Token만 허용한다. */
    public boolean validateAccessToken(String token) {
        return validateToken(token) && TYPE_ACCESS.equals(getClaims(token).get(CLAIM_TYPE, String.class));
    }

    /** 재발급에는 Refresh Token만 허용한다. */
    public boolean validateRefreshToken(String token) {
        return validateToken(token) && TYPE_REFRESH.equals(getClaims(token).get(CLAIM_TYPE, String.class));
    }

    private Claims getClaims(String token) {
        return Jwts.parser()                       // 0.12.x:  parserBuilder() =>parser()
                .verifyWith(key)                   // 0.12.x: setSigningKey => verifyWith
                .build()
                .parseSignedClaims(token)          // 0.12.x: parseClaimsJws => parseSignedClaims
                .getPayload();                     // 0.12.x: getBody() => getPayload()
    }
}