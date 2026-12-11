package com.flowork.flowork.contribution;

import com.flowork.flowork.domain.activity.entity.ActivityLog;
import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.event.ActivityLogEvent;
import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.chat.entity.RoomType;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.chat.repository.MentionRepository;
import com.flowork.flowork.domain.chat.repository.MessageRepository;
import com.flowork.flowork.domain.chat.service.ChatRoomService;
import com.flowork.flowork.domain.contribution.dto.ContributionResponse;
import com.flowork.flowork.domain.contribution.service.ContributionService;
import com.flowork.flowork.domain.task.dto.CreateTaskRequest;
import com.flowork.flowork.domain.task.dto.TaskResponse;
import com.flowork.flowork.domain.task.entity.TaskStatus;
import com.flowork.flowork.domain.task.repository.TaskRepository;
import com.flowork.flowork.domain.task.service.TaskService;
import com.flowork.flowork.domain.user.entity.Role;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Flowork 핵심 설계 결정을 검증하는 통합 테스트.
 * - AFTER_COMMIT + @Async 구조라 클래스에 @Transactional을 걸지 않는다 (걸면 커밋이 안 일어남).
 * - Redis 없이 돌도록 캐시만 로컬 ConcurrentMap으로 대체한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(ContributionIntegrationTest.LocalCacheConfig.class)
class ContributionIntegrationTest {

    @TestConfiguration
    static class LocalCacheConfig {
        @Bean
        @Primary
        CacheManager testCacheManager() {
            return new ConcurrentMapCacheManager("contrib:summary", "contrib:health");
        }
    }

    @Autowired UserRepository userRepository;
    @Autowired ChatRoomRepository chatRoomRepository;
    @Autowired ChatRoomMemberRepository chatRoomMemberRepository;
    @Autowired MessageRepository messageRepository;
    @Autowired MentionRepository mentionRepository;
    @Autowired TaskRepository taskRepository;
    @Autowired ActivityLogRepository activityLogRepository;
    @Autowired ChatRoomService chatRoomService;
    @Autowired TaskService taskService;
    @Autowired ContributionService contributionService;
    @Autowired ApplicationEventPublisher eventPublisher;
    @Autowired PlatformTransactionManager txManager;
    @Autowired CacheManager cacheManager;

    @BeforeEach
    void clean() {
        mentionRepository.deleteAll();
        activityLogRepository.deleteAll();
        taskRepository.deleteAll();
        messageRepository.deleteAll();
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        userRepository.deleteAll();
        cacheManager.getCacheNames().forEach(n -> cacheManager.getCache(n).clear());
    }

    // ---------- helpers ----------

    private User newUser(String name) {
        return userRepository.save(User.builder()
                .username(name).email(name + "@test.com").password("pw").role(Role.USER).build());
    }

    private Long newRoom(User host, User... members) {
        Long roomId = chatRoomService.createRoom("room-" + host.getUsername(), RoomType.GROUP, host.getId()).getId();
        for (User m : members) chatRoomService.joinRoom(roomId, m.getId());
        return roomId;
    }

    private TaskResponse newTask(Long roomId, User creator, User assignee) {
        CreateTaskRequest req = new CreateTaskRequest();
        ReflectionTestUtils.setField(req, "title", "task");
        ReflectionTestUtils.setField(req, "roomId", roomId);
        ReflectionTestUtils.setField(req, "assigneeId", assignee.getId());
        return taskService.createTask(req, creator.getId());
    }

    private ContributionResponse of(Long roomId, User user) {
        return contributionService.getContributions(roomId).stream()
                .filter(c -> c.getUserId().equals(user.getId()))
                .findFirst().orElseThrow();
    }

    private void waitUntil(BooleanSupplier condition, String message) {
        long deadline = System.currentTimeMillis() + 5_000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) return;
            try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        throw new AssertionError("시간 초과: " + message);
    }

    // ---------- tests ----------

    @Test
    @DisplayName("이미 완료된 Task를 다시 완료로 바꿔도 완료 시각(소요 시간)은 바뀌지 않는다")
    void recompletingKeepsCompletedAt() throws Exception {
        User host = newUser("host");
        User dev = newUser("dev");
        Long roomId = newRoom(host, dev);
        TaskResponse task = newTask(roomId, host, dev);

        TaskResponse first = taskService.updateStatus(task.getId(), TaskStatus.COMPLETED, dev.getId());
        Thread.sleep(20);
        TaskResponse again = taskService.updateStatus(task.getId(), TaskStatus.COMPLETED, dev.getId());

        // DB 저장 정밀도(마이크로초) 차이를 없애려고 밀리초로 비교한다. 다시 완료했다면 20ms 이상 차이가 난다
        assertThat(again.getCompletedAt().truncatedTo(java.time.temporal.ChronoUnit.MILLIS))
                .isEqualTo(first.getCompletedAt().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
    }

    @Test
    @DisplayName("완료 Task 수는 로그가 아니라 현재 상태 기준 - 완료 후 되돌리면 차감, 로그는 이력으로 남는다")
    void completedCountFollowsCurrentState() {
        User host = newUser("host");
        User dev = newUser("dev");
        Long roomId = newRoom(host, dev);

        TaskResponse task = newTask(roomId, host, dev);

        taskService.updateStatus(task.getId(), TaskStatus.COMPLETED, dev.getId());
        assertThat(of(roomId, dev).getTaskCompletedCount()).isEqualTo(1);

        // 되돌리면 현재 상태 기준이므로 0으로 돌아와야 한다 (캐시 무효화도 함께 검증)
        taskService.updateStatus(task.getId(), TaskStatus.IN_PROGRESS, dev.getId());
        assertThat(of(roomId, dev).getTaskCompletedCount()).isZero();

        // 로그는 append-only 이력: TASK_COMPLETED 기록 1건은 그대로
        waitUntil(() -> countLogs(roomId, ActivityType.TASK_COMPLETED) == 1, "TASK_COMPLETED 로그 기록");
        assertThat(countLogs(roomId, ActivityType.TASK_COMPLETED)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 유저가 두 방에 있어도 집계는 방 단위로 분리된다")
    void contributionsAreScopedPerRoom() {
        User u = newUser("both");
        Long roomA = newRoom(u);
        Long roomB = newRoom(u);

        publish(u, roomA, ActivityType.MESSAGE_CREATED, 1L);
        publish(u, roomA, ActivityType.MESSAGE_CREATED, 2L);
        publish(u, roomB, ActivityType.MESSAGE_CREATED, 3L);
        waitUntil(() -> activityLogRepository.count() == 3, "로그 3건 기록");

        assertThat(of(roomA, u).getMessageCount()).isEqualTo(2);
        assertThat(of(roomB, u).getMessageCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("트랜잭션이 롤백되면 이벤트 리스너가 실행되지 않아 유령 로그가 남지 않는다")
    void rolledBackTransactionLeavesNoActivityLog() throws InterruptedException {
        User u = newUser("rollback");
        Long roomId = newRoom(u);
        long ghostRef = 999_001L;
        long sentinelRef = 999_002L;

        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            publish(u, roomId, ActivityType.TASK_CREATED, ghostRef);
            status.setRollbackOnly();
        });

        // 대조군: 트랜잭션 밖에서 발행한 이벤트는 정상 기록된다 (비동기가 살아있다는 증거)
        publish(u, roomId, ActivityType.MESSAGE_CREATED, sentinelRef);
        waitUntil(() -> hasLog(sentinelRef), "sentinel 로그 기록");
        Thread.sleep(300); // 롤백된 이벤트가 뒤늦게 처리될 여지까지 기다린 뒤 확인

        assertThat(hasLog(ghostRef)).isFalse();
    }

    @Test
    @DisplayName("방 멤버가 아닌 유저를 담당자로 지정하면 거부된다")
    void cannotAssignNonMember() {
        User host = newUser("host2");
        User outsider = newUser("outsider");
        Long roomId = newRoom(host);

        assertThatThrownBy(() -> newTask(roomId, host, outsider))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("팀 건강도(health)도 방 단위로 집계된다 - 다른 방 메시지가 섞이지 않는다")
    void healthIsScopedPerRoom() {
        User u = newUser("healthy");
        Long roomA = newRoom(u);
        Long roomB = newRoom(u);

        publish(u, roomA, ActivityType.MESSAGE_CREATED, 1L);
        publish(u, roomB, ActivityType.MESSAGE_CREATED, 2L);
        publish(u, roomB, ActivityType.MESSAGE_CREATED, 3L);
        waitUntil(() -> activityLogRepository.count() == 3, "로그 3건 기록");

        assertThat(contributionService.getRoomHealth(roomA).getTotalMessages()).isEqualTo(1);
        assertThat(contributionService.getRoomHealth(roomB).getTotalMessages()).isEqualTo(2);
    }

    // ---------- private ----------

    private void publish(User u, Long roomId, ActivityType type, Long ref) {
        eventPublisher.publishEvent(new ActivityLogEvent(u.getId(), roomId, type, ref));
    }

    private long countLogs(Long roomId, ActivityType type) {
        List<ActivityLog> all = activityLogRepository.findAll();
        return all.stream().filter(l -> roomId.equals(l.getRoomId()) && l.getType() == type).count();
    }

    private boolean hasLog(long referenceId) {
        return activityLogRepository.findAll().stream()
                .anyMatch(l -> l.getReferenceId() != null && l.getReferenceId() == referenceId);
    }
}
