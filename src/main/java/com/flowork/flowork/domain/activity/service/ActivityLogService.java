package com.flowork.flowork.domain.activity.service;

import com.flowork.flowork.domain.activity.entity.ActivityLog;
import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.event.ActivityLogEvent;
import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.contribution.evictor.ContributionCacheEvictor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;
    private final ContributionCacheEvictor cacheEvictor;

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

            log.info("ActivityLog 기록 - userId: {}, type: {}, referenceId: {}",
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

    // chatRoom 멤버 전체 집계
    public Map<Long, Map<ActivityType, Long>> getRoomActivitySummary(List<Long> userIds) {
        return userIds.stream()
                .collect(Collectors.toMap(
                        userId -> userId,
                        this::getActivitySummary
                ));
    }
}