package com.flowork.flowork.support;

import com.flowork.flowork.security.jwt.RefreshTokenStore;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 테스트용 Refresh Token 저장소 (Redis 없이 실행). TTL은 무시한다. */
public class InMemoryRefreshTokenStore implements RefreshTokenStore {

    private final Map<String, Long> tokens = new ConcurrentHashMap<>();

    @Override
    public void save(String tokenId, Long userId, Duration ttl) {
        tokens.put(tokenId, userId);
    }

    @Override
    public boolean consume(String tokenId, Long userId) {
        Long owner = tokens.remove(tokenId);
        return owner != null && owner.equals(userId);
    }

    @Override
    public void revokeAll(Long userId) {
        tokens.values().removeIf(userId::equals);
    }

    public void clear() {
        tokens.clear();
    }
}
