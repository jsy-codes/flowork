package com.flowork.flowork.security.jwt;

import java.time.Duration;

/**
 * 발급한 Refresh Token(jti)을 서버에 기록한다.
 * 한 번 쓴 토큰은 지워서 재사용을 막고(회전), 로그아웃 시 폐기한다.
 */
public interface RefreshTokenStore {

    void save(String tokenId, Long userId, Duration ttl);

    /** 토큰을 꺼내면서 지운다. 저장소에 없으면(이미 썼거나 폐기됨) false. */
    boolean consume(String tokenId, Long userId);

    /** 유저의 모든 Refresh Token 폐기 (재사용 감지 시) */
    void revokeAll(Long userId);
}
