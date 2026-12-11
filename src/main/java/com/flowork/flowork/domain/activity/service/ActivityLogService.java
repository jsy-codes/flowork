package com.flowork.flowork.domain.activity.service;

import com.flowork.flowork.domain.activity.entity.ActivityLog;
import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.event.ActivityLogEvent;
import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.contribution.evictor.ContributionCacheEvictor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;
    private final ContributionCacheEvictor cacheEvictor;
    private final ChatRoomMemberRepository chatRoomMemberRepository;

    // 이벤트 리스너
    @Async("activityExecutor")
    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT,
            fallbackExecution = true
    )
    public void handleActivityLogEvent(ActivityLogEvent event) {

        ActivityLog logEntry = ActivityLog.builder()
                .userId(event.getUserId())
                .roomId(event.getRoomId())
                .type(event.getType())
                .referenceId(event.getReferenceId())
                .build();

        // 1. ActivityLog 저장
        try {
            activityLogRepository.save(logEntry);

            log.debug("ActivityLog 기록 - userId: {}, type: {}, referenceId: {}",
                    logEntry.getUserId(),
                    logEntry.getType(),
                    logEntry.getReferenceId());

        } catch (Exception e) {
            log.error("ActivityLog 기록 실패 - userId: {}, roomId: {}, type: {}",
                    event.getUserId(),
                    event.getRoomId(),
                    event.getType(),
                    e);

            return; // 저장 실패 시 이후 작업 중단
        }

        // 2. 캐시 무효화
        try {
            cacheEvictor.evict(event.getRoomId());

        } catch (Exception e) {
            log.warn("캐시 무효화 실패 - roomId: {}",
                    event.getRoomId(), e);
        }
    }

    // 유저별 활동 집계
    public Map<ActivityType, Long> getActivitySummary(Long userId) {
        return activityLogRepository.findByUserId(userId).stream()
                .collect(Collectors.groupingBy(ActivityLog::getType, Collectors.counting()));
    }

    /**
     * 채팅방 멤버별 활동 집계 — 이 방의 로그만, 이 방의 멤버만 센다.
     * userIds를 주면 그중 방 멤버인 유저만 남긴다 (다른 방 활동이나 외부 유저 활동은 노출하지 않음).
     * 방 전체를 GROUP BY 한 번으로 집계하므로 유저 수만큼 쿼리가 늘지 않는다.
     */
    public Map<Long, Map<ActivityType, Long>> getRoomActivitySummary(Long roomId, List<Long> userIds) {
        Set<Long> targets = new LinkedHashSet<>(chatRoomMemberRepository.findUserIdsByChatRoomId(roomId));
        if (userIds != null && !userIds.isEmpty()) {
            targets.retainAll(new HashSet<>(userIds));
        }

        Map<Long, Map<ActivityType, Long>> result = new LinkedHashMap<>();
        targets.forEach(id -> result.put(id, new EnumMap<>(ActivityType.class)));
        for (Object[] row : activityLogRepository.countGroupByUserAndType(roomId)) {
            Map<ActivityType, Long> counts = result.get((Long) row[0]);
            if (counts != null) {
                counts.put((ActivityType) row[1], (Long) row[2]);
            }
        }
        return result;
    }
}