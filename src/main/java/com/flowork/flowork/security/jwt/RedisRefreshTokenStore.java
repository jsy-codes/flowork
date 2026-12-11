package com.flowork.flowork.security.jwt;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Set;

/**
 * Redis 키
 * - refresh:{jti}          → userId (TTL = Refresh Token 만료 시간)
 * - refresh:user:{userId}  → 그 유저의 jti 집합 (전체 폐기용)
 */
@Component
@RequiredArgsConstructor
public class RedisRefreshTokenStore implements RefreshTokenStore {

    private static final String TOKEN_KEY = "refresh:";
    private static final String USER_KEY = "refresh:user:";

    private final RedisTemplate<String, String> redisTemplate;

    @Override
    public void save(String tokenId, Long userId, Duration ttl) {
        redisTemplate.opsForValue().set(TOKEN_KEY + tokenId, String.valueOf(userId), ttl);
        redisTemplate.opsForSet().add(USER_KEY + userId, tokenId);
        redisTemplate.expire(USER_KEY + userId, ttl);
    }

    @Override
    public boolean consume(String tokenId, Long userId) {
        // GETDEL: 같은 토큰으로 동시에 두 번 재발급을 요청해도 한쪽만 성공한다
        String owner = redisTemplate.opsForValue().getAndDelete(TOKEN_KEY + tokenId);
        redisTemplate.opsForSet().remove(USER_KEY + userId, tokenId);
        return owner != null && owner.equals(String.valueOf(userId));
    }

    @Override
    public void revokeAll(Long userId) {
        Set<String> tokenIds = redisTemplate.opsForSet().members(USER_KEY + userId);
        if (tokenIds != null) {
            tokenIds.forEach(id -> redisTemplate.delete(TOKEN_KEY + id));
        }
        redisTemplate.delete(USER_KEY + userId);
    }
}
