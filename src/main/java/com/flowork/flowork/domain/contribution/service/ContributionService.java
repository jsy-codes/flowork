package com.flowork.flowork.domain.contribution.service;

import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.repository.ActivityLogRepository;
import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.ChatRoomMember;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.contribution.dto.ContributionResponse;
import com.flowork.flowork.domain.contribution.dto.RoomHealthResponse;
import com.flowork.flowork.domain.task.entity.Task;
import com.flowork.flowork.domain.task.entity.TaskStatus;
import com.flowork.flowork.domain.task.repository.TaskRepository;
import com.flowork.flowork.domain.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ContributionService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ActivityLogRepository activityLogRepository;
    private final TaskRepository taskRepository;

    /**
     * 채팅방 멤버별 기여 breakdown
     * Redis 캐싱 - contrib:summary:{roomId}, TTL 10 minutes.
     * 26/11/05 updated
     */
    @Cacheable(value = "contrib:summary", key = "#roomId")
    public List<ContributionResponse> getContributions(Long roomId) {
        return calculateContributions(roomId);
    }

    /**
     * 팀 건강도 집계
     */
    @Cacheable(value = "contrib:health", key = "#roomId")
    public RoomHealthResponse getRoomHealth(Long roomId) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 채팅방입니다."));

        List<User> members = chatRoomMemberRepository.findByChatRoom(room).stream()
                .map(m -> m.getUser())
                .toList();

        // 전체 메시지 수 (이 방 기준 1쿼리)
        long totalMessages = activityLogRepository
                .countByRoomIdAndType(roomId, ActivityType.MESSAGE_CREATED);

        // Task 통계
        List<Task> allTasks = taskRepository.findByChatRoom(room);
        List<Task> completedTasks = taskRepository.findCompletedByChatRoom(room);

        // 평균 완료 소요 시간
        OptionalDouble avgMinutes = completedTasks.stream()
                .filter(t -> t.getDurationMinutes() != null)
                .mapToLong(Task::getDurationMinutes)
                .average();

        // 활동한 멤버 수 — 이 방에서 메시지를 보낸 멤버 (1쿼리)
        Set<Long> memberIds = members.stream().map(User::getId).collect(Collectors.toSet());
        long activeMemberCount = activityLogRepository
                .findDistinctUserIdsByRoomIdAndType(roomId, ActivityType.MESSAGE_CREATED).stream()
                .filter(memberIds::contains)
                .count();

        double completionRate = allTasks.isEmpty() ? 0.0
                : (completedTasks.size() * 100.0 / allTasks.size());

        return new RoomHealthResponse(
                roomId,
                totalMessages,
                allTasks.size(),
                completedTasks.size(),
                Math.round(completionRate * 10) / 10.0,
                avgMinutes.isPresent() ? avgMinutes.getAsDouble() : null,
                activeMemberCount
        );
    }

//    /** 캐시 무효화 — 새 메시지/Task 발생 시 호출 */
//    @CacheEvict(value = {"contrib:summary", "contrib:health"}, key = "#roomId")
//    public void evictCache(Long roomId) {}
//
//    private ContributionResponse buildContribution(User user, ChatRoom room) {
//        Long userId = user.getId();
//
//        long messageCount = activityLogRepository
//                .countByUserIdAndType(userId, ActivityType.MESSAGE_CREATED);
//        long mentionCount = activityLogRepository
//                .countByUserIdAndType(userId, ActivityType.MENTION_RECEIVED);
//        long taskCreatedCount = activityLogRepository
//                .countByUserIdAndType(userId, ActivityType.TASK_CREATED);
//        long taskCompletedCount = activityLogRepository
//                .countByUserIdAndType(userId, ActivityType.TASK_COMPLETED);
//
//        // 평균 완료 소요 시간
//        List<Task> completedTasks = taskRepository.findByAssigneeAndStatus(user, TaskStatus.COMPLETED);
//        OptionalDouble avg = completedTasks.stream()
//                .filter(t -> t.getDurationMinutes() != null)
//                .mapToLong(Task::getDurationMinutes)
//                .average();
//
//        return new ContributionResponse(
//                userId,
//                user.getUsername(),
//                messageCount,
//                mentionCount,
//                taskCreatedCount,
//                taskCompletedCount,
//                avg.isPresent() ? avg.getAsDouble() : null
//        );
//    }
    //** CSV Export(FE 추가예정.) - 멤버별 기여 breakdown
    public byte[] exportContributionsCsv(Long roomId) {
        List<ContributionResponse> contributions = calculateContributions(roomId); // 항상 최신

        StringBuilder csv = new StringBuilder();

        // 헤더
        csv.append("userId,username,messageCount,mentionCount,taskCreatedCount,taskCompletedCount,avgCompletionMinutes\n");

        // 데이터 행
        for (ContributionResponse c : contributions) {
            csv.append(c.getUserId()).append(",")
                    .append(csvField(c.getUsername())).append(",")
                    .append(c.getMessageCount()).append(",")
                    .append(c.getMentionCount()).append(",")
                    .append(c.getTaskCreatedCount()).append(",")
                    .append(c.getTaskCompletedCount()).append(",")
                    .append(c.getAvgCompletionMinutes() != null ? c.getAvgCompletionMinutes() : "").append("\n");
        }

        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * 사용자가 입력한 문자열을 CSV 칸에 안전하게 넣는다.
     * - =, +, -, @, 탭, CR로 시작하면 엑셀이 수식으로 실행하므로 앞에 '를 붙인다 (CSV injection 방지)
     * - 쉼표·따옴표·줄바꿈이 있으면 따옴표로 감싸고 내부 따옴표는 두 번 쓴다
     */
    static String csvField(String value) {
        if (value == null) return "";
        String v = value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
    // ContributionService
    private List<ContributionResponse> calculateContributions(Long roomId) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 채팅방입니다."));

        // 로그 집계: userId → (type → count)   (TASK_COMPLETED는 아래에서 안 씀)
        Map<Long, Map<ActivityType, Long>> counts = new HashMap<>();
        for (Object[] row : activityLogRepository.countGroupByUserAndType(roomId)) {
            counts.computeIfAbsent((Long) row[0], k -> new EnumMap<>(ActivityType.class))
                    .put((ActivityType) row[1], (Long) row[2]);
        }

        // 현재 COMPLETED인 Task를 담당자별로 묶기
        Map<Long, List<Task>> completedByAssignee =
                taskRepository.findCompletedByChatRoom(room).stream()
                        .collect(Collectors.groupingBy(t -> t.getAssignee().getId()));

        return chatRoomMemberRepository.findByChatRoom(room).stream()
                .map(ChatRoomMember::getUser)
                .map(user -> {
                    Map<ActivityType, Long> c = counts.getOrDefault(user.getId(), Map.of());
                    List<Task> done = completedByAssignee.getOrDefault(user.getId(), List.of());

                    OptionalDouble avg = done.stream()
                            .map(Task::getDurationMinutes)
                            .filter(Objects::nonNull)
                            .mapToLong(Long::longValue)
                            .average();

                    return new ContributionResponse(
                            user.getId(),
                            user.getUsername(),
                            c.getOrDefault(ActivityType.MESSAGE_CREATED, 0L),
                            c.getOrDefault(ActivityType.MENTION_RECEIVED, 0L),
                            c.getOrDefault(ActivityType.TASK_CREATED, 0L),
                            done.size(),                                   // ← 로그가 아닌 현재 상태
                            avg.isPresent() ? avg.getAsDouble() : null);
                })
                .toList();
    }
}