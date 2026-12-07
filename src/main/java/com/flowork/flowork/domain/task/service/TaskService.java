package com.flowork.flowork.domain.task.service;

import com.flowork.flowork.domain.activity.entity.ActivityType;
import com.flowork.flowork.domain.activity.event.ActivityLogEvent;
import com.flowork.flowork.domain.activity.service.ActivityLogService;
import com.flowork.flowork.domain.chat.entity.ChatRoom;
import com.flowork.flowork.domain.chat.entity.Message;
import com.flowork.flowork.domain.chat.repository.ChatRoomMemberRepository;
import com.flowork.flowork.domain.chat.repository.ChatRoomRepository;
import com.flowork.flowork.domain.chat.repository.MessageRepository;
import com.flowork.flowork.domain.contribution.evictor.ContributionCacheEvictor;
import com.flowork.flowork.domain.task.dto.CreateTaskRequest;
import com.flowork.flowork.domain.task.dto.TaskResponse;
import com.flowork.flowork.domain.task.entity.Task;
import com.flowork.flowork.domain.task.entity.TaskStatus;
import com.flowork.flowork.domain.task.repository.TaskRepository;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public TaskResponse createTask(CreateTaskRequest request, Long creatorId) {
        ChatRoom room = findRoom(request.getRoomId());
        User creator = userService.findById(creatorId);
        User assignee = userService.findById(request.getAssigneeId());

        validateMember(room, creator, "방 멤버만 Task를 만들 수 있습니다.");
        validateMember(room, assignee, "담당자는 방 멤버여야 합니다.");

        Message message = (request.getMessageId() == null) ? null
                : messageRepository.findById(request.getMessageId())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 메시지입니다."));

        Task task = taskRepository.save(Task.builder()
                .title(request.getTitle())
                .chatRoom(room)
                .assignee(assignee)
                .message(message)
                .build());

        publish(creatorId, room.getId(), ActivityType.TASK_CREATED, task.getId());
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse updateStatus(Long taskId, TaskStatus status, Long userId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 Task입니다."));

        Long roomId = task.getChatRoom().getId();
        validateMember(task.getChatRoom(), userService.findById(userId), "방 멤버만 Task 상태를 바꿀 수 있습니다.");

        TaskStatus before = task.getStatus();

        task.updateStatus(status);

        if (before != status) {   // 실제로 바뀐 경우만 캐시 무효화
            eventPublisher.publishEvent(new ContributionCacheEvictor.TaskStatusChangedEvent(roomId));
        }
        if (status == TaskStatus.COMPLETED && before != TaskStatus.COMPLETED) {
            publish(userId, roomId, ActivityType.TASK_COMPLETED, task.getId());   // 이력용 로그
        }
        return TaskResponse.from(task);
    }

    public List<TaskResponse> getTasksByRoom(Long roomId) {
        return taskRepository.findByChatRoom(findRoom(roomId)).stream()
                .map(TaskResponse::from)
                .toList();
    }

    public List<TaskResponse> getMyTasks(Long userId) {
        return taskRepository.findByAssignee(userService.findById(userId)).stream()
                .map(TaskResponse::from)
                .toList();
    }

    // ---- private helpers ----

    private ChatRoom findRoom(Long roomId) {
        return chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 채팅방입니다."));
    }

    private void validateMember(ChatRoom room, User user, String message) {
        if (!chatRoomMemberRepository.existsByChatRoomAndUser(room, user)) {
            throw new IllegalArgumentException(message);
        }
    }

    private void publish(Long userId, Long roomId, ActivityType type, Long referenceId) {
        eventPublisher.publishEvent(new ActivityLogEvent(userId, roomId, type, referenceId));
    }
}