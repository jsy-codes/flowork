package com.flowork.flowork.domain.contribution.evictor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ContributionCacheEvictor {

    public record TaskStatusChangedEvent(Long roomId) {}

    private final CacheManager cacheManager;

    public void evict(Long roomId) {
        if (roomId == null) return;
        for (String name : List.of("contrib:summary", "contrib:health")) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) cache.evict(roomId);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTaskStatusChanged(TaskStatusChangedEvent event) {
        evict(event.roomId());
    }
}