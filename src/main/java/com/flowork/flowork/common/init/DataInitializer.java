package com.flowork.flowork.common.init;

import com.flowork.flowork.domain.chat.dto.ChatMessageResponse;
import com.flowork.flowork.domain.chat.entity.Message;
import com.flowork.flowork.domain.chat.entity.RoomType;
import com.flowork.flowork.domain.chat.service.ChatRoomService;
import com.flowork.flowork.domain.chat.service.MentionService;
import com.flowork.flowork.domain.chat.service.MessageService;
import com.flowork.flowork.domain.task.dto.CreateTaskRequest;
import com.flowork.flowork.domain.task.entity.TaskStatus;
import com.flowork.flowork.domain.task.service.TaskService;
import com.flowork.flowork.domain.user.entity.User;
import com.flowork.flowork.domain.user.repository.UserRepository;
import com.flowork.flowork.domain.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * 로컬 개발/시연용 샘플 데이터.
 * - prod, test 프로필에서는 실행되지 않는다. (Docker 이미지는 prod 프로필로 기동)
 * - 이미 샘플 계정이 있으면 건너뛴다 (재시작해도 중복 생성 없음).
 * - SQL 직접 삽입이 아니라 서비스를 호출하므로 ActivityLog 이벤트가 실제 흐름대로 쌓인다.
 *
 * 데모 계정: alice / bob / carol  (이메일 {name}@flowork.dev, 비밀번호 password1234)
 */
@Slf4j
@Component
@Profile("!prod & !test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private static final String PASSWORD = "password1234";

    private final UserRepository userRepository;
    private final UserService userService;
    private final ChatRoomService chatRoomService;
    private final MessageService messageService;
    private final MentionService mentionService;
    private final TaskService taskService;

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.existsByEmail("alice@flowork.dev")) {
            log.info("샘플 데이터가 이미 있어 건너뜁니다.");
            return;
        }

        Long alice = userService.register("alice", "alice@flowork.dev", PASSWORD);
        Long bob = userService.register("bob", "bob@flowork.dev", PASSWORD);
        Long carol = userService.register("carol", "carol@flowork.dev", PASSWORD);

        Long roomId = chatRoomService.createRoom("Flowork 데모 팀", RoomType.GROUP, alice).getId();
        chatRoomService.joinRoom(roomId, bob);
        chatRoomService.joinRoom(roomId, carol);

        // 대화 (alice 주도, bob 보통, carol 적게) - 멘션 포함
        say(roomId, alice, "이번 스프린트 시작합니다. @bob 로그인 API 부탁해요");
        say(roomId, bob, "넵, 오늘 안에 올릴게요");
        say(roomId, alice, "@carol 대시보드 화면 담당해주세요");
        say(roomId, carol, "알겠습니다!");
        say(roomId, bob, "로그인 API 올렸어요 @alice 리뷰 부탁드려요");
        say(roomId, alice, "확인했어요, 좋습니다");
        say(roomId, alice, "다음은 Task 연동 진행할게요");
        say(roomId, bob, "@alice Redis 캐싱도 같이 볼까요?");

        // Task (alice가 생성, 일부 완료)
        Long t1 = task(roomId, alice, "로그인 API 구현", bob);
        Long t2 = task(roomId, alice, "대시보드 화면 구현", carol);
        Long t3 = task(roomId, alice, "Redis 캐싱 적용", bob);
        task(roomId, alice, "배포 환경 구성", alice);

        taskService.updateStatus(t1, TaskStatus.COMPLETED, bob);
        taskService.updateStatus(t2, TaskStatus.IN_PROGRESS, carol);
        taskService.updateStatus(t3, TaskStatus.IN_PROGRESS, bob);

        log.info("샘플 데이터 생성 완료 - roomId: {}, 계정: alice/bob/carol (비밀번호 {})", roomId, PASSWORD);
    }

    private void say(Long roomId, Long senderId, String content) {
        ChatMessageResponse saved = messageService.saveMessage(roomId, senderId, content);
        Message message = messageService.findById(saved.getId());
        User sender = userService.findById(senderId);
        mentionService.processMentions(message, sender);
    }

    private Long task(Long roomId, Long creatorId, String title, Long assigneeId) {
        return taskService.createTask(new CreateTaskRequest(title, roomId, assigneeId, null), creatorId).getId();
    }
}
